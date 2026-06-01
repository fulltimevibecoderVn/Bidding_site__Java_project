package com.bidvault.networking;

import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.dto.Auction;
import com.bidvault.service.AuctionService;
import com.bidvault.service.AuthService;
import com.bidvault.repository.UserRepository;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Client-side proxy — tầng trung gian giữa UI (controllers) và AuctionServer.
 *
 * <p><b>Vai trò:</b> Các controller KHÔNG gọi trực tiếp AuctionService hay DB.
 * Thay vào đó, chúng gọi ServerClient (ví dụ: serverClient.placeBid(...)).
 * ServerClient quyết định gửi Request qua network hay gọi service local.</p>
 *
 * <p><b>Kiến trúc dual-socket:</b>
 * <ul>
 *   <li><b>RPC Socket (Port 9999):</b> Client gửi Request, Server trả Response
 *       đồng bộ (blocking). Luồng: sendRequest() → write Request → read Response.</li>
 *   <li><b>Push Socket (Port 10000):</b> Server chủ động gửi Message realtime.
 *       Thread daemon "push-listener" đọc liên tục, phân phát đến messageListeners.</li>
 * </ul>
 * </p>
 *
 * <p><b>LOCAL mode (fallback):</b> Nếu không kết nối được server (server chưa chạy,
 * firewall block...), tất cả method tự động gọi AuctionService/AuthService trực tiếp
 * — không qua network. Hữu ích để chạy app solo không cần server riêng.</p>
 *
 * <p><b>Singleton Pattern:</b> Chỉ 1 instance dùng chung toàn app.
 * UI controllers lấy instance qua ServerClient.getInstance().</p>
 *
 * <p><b>Push Listener + messageListeners:</b>
 * Các controller đăng ký Consumer&lt;Message&gt; để nhận sự kiện realtime.
 * Ví dụ: BiddingRoomController đăng ký để cập nhật giá khi có BID_UPDATE.
 * Khi rời trang, controller gọi removeMessageListener() để hủy đăng ký.</p>
 *
 * @see AuctionServer  Server nhận Request và xử lý
 * @see Request        Object gửi từ Client → Server
 * @see Response       Object nhận từ Server → Client
 * @see Message        Object Server push về Client (không cần Request)
 */
public class ServerClient {

    // ═══════════════════════════════════════════════════════
    // Singleton Pattern với Double-Checked Locking
    // ═══════════════════════════════════════════════════════

    /**
     * Instance duy nhất — volatile để đảm bảo Double-Checked Locking đúng đắn.
     * volatile ngăn CPU reorder khiến instance được gán trước khi constructor hoàn tất.
     */
    private static volatile ServerClient instance;

    /**
     * Trả về instance duy nhất của ServerClient (Singleton DCL).
     *
     * @return Instance dùng chung toàn ứng dụng
     */
    public static ServerClient getInstance() {
        if (instance == null) {                            // Lần 1: không lock (nhanh)
            synchronized (ServerClient.class) {
                if (instance == null) {                    // Lần 2: trong lock (thread-safe)
                    instance = new ServerClient();
                }
            }
        }
        return instance;
    }

    // ═══════════════════════════════════════════════════════
    // RPC Socket — kênh đồng bộ Request/Response
    // ═══════════════════════════════════════════════════════

    /** Socket RPC kết nối đến Server (Port 9999). */
    private Socket rpcSocket;

    /** Stream ghi Request ra RPC socket → Server. */
    private ObjectOutputStream rpcOut;

    /** Stream đọc Response từ RPC socket ← Server. */
    private ObjectInputStream rpcIn;

    // ═══════════════════════════════════════════════════════
    // Push Socket — kênh nhận Message realtime từ Server
    // ═══════════════════════════════════════════════════════

    /** Socket push nhận Message từ Server (Port 10000). Chỉ đọc, không ghi. */
    private Socket pushSocket;

    /** Stream đọc Message từ push socket ← Server. */
    private ObjectInputStream pushIn;

    /**
     * Trạng thái kết nối hiện tại.
     * true = đang kết nối network, false = LOCAL mode hoặc mất kết nối.
     */
    private boolean connected = false;

    // ═══════════════════════════════════════════════════════
    // Push Listeners — nhận Message realtime
    // ═══════════════════════════════════════════════════════

    /**
     * Danh sách listener nhận Message push từ Server.
     *
     * <p>{@code Consumer<Message>}: interface functional (Java 8+) nhận Message và xử lý.
     * Ví dụ: {@code listener = msg -> updateUI(msg)} — lambda là Consumer.</p>
     *
     * <p>{@code CopyOnWriteArrayList}: thread-safe list đặc biệt.
     * Mọi thao tác ghi (add/remove) tạo bản sao mới → đọc không cần lock.
     * Phù hợp khi iterate (push-listener thread đọc) thường xuyên hơn ghi (add/remove).</p>
     */
    private final List<Consumer<Message>> messageListeners = new CopyOnWriteArrayList<>();

    // ═══════════════════════════════════════════════════════
    // Local fallback — dùng khi không kết nối được Server
    // ═══════════════════════════════════════════════════════

    /**
     * Service đấu giá cho LOCAL mode.
     * Gọi trực tiếp AuctionService khi không có server.
     */
    private final AuctionService localAuctionService = AuctionService.getInstance();

    /**
     * Service xác thực cho LOCAL mode.
     * Gọi trực tiếp AuthService khi không có server.
     */
    private final AuthService localAuthService = AuthService.getInstance();

    /** Constructor private — chỉ tạo qua getInstance() (Singleton). */
    private ServerClient() {}

    /**
     * Kết nối đến server tại địa chỉ và cổng chỉ định.
     *
     * <p><b>Thứ tự khởi tạo:</b>
     * <ol>
     *   <li>Tạo RPC socket → ObjectOutputStream (ghi trước, gửi header)</li>
     *   <li>Flush OOS header → quan trọng để server tạo OIS không bị deadlock</li>
     *   <li>Tạo OIS (đọc header của server)</li>
     *   <li>Tạo push socket → OIS (chỉ đọc từ server)</li>
     *   <li>Khởi động push-listener thread</li>
     * </ol>
     * </p>
     *
     * <p><b>Nếu thất bại:</b> Bắt IOException → in log → connected=false → LOCAL mode.
     * App vẫn chạy được, chỉ không có realtime push.</p>
     *
     * @param host Địa chỉ IP hoặc hostname của server
     * @param port Cổng RPC (push port = port + 1)
     * @return true nếu kết nối thành công, false nếu LOCAL mode
     */
    public boolean connect(String host, int port) {
        try {
            // [1] Kết nối RPC socket (Port 9999)
            rpcSocket = new Socket(host, port);

            // [2] Tạo OOS trước OIS (tránh deadlock)
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush(); // Flush header bytes ngay

            // [3] Tạo OIS đọc Response từ server
            rpcIn = new ObjectInputStream(rpcSocket.getInputStream());

            // [4] Kết nối push socket (Port 10000 = port + 1)
            pushSocket = new Socket(host, port + 1);

            // [5] Chỉ cần OIS cho push socket (server gửi, client chỉ nhận)
            pushIn = new ObjectInputStream(pushSocket.getInputStream());

            connected = true; // Đánh dấu đã kết nối thành công
            System.out.println("[Client] Kết nối thành công: " + host + ":" + port);

            startPushListener(); // Khởi động thread đọc Message realtime
            return true;

        } catch (IOException e) {
            // Không kết nối được → chuyển sang LOCAL mode (gọi trực tiếp service)
            System.out.println("[Client] Không kết nối được → LOCAL mode. (" + e.getMessage() + ")");
            connected = false;
            return false;
        }
    }

    /**
     * Kết nối đến server mặc định (localhost:9999).
     * Shortcut cho connect("localhost", AuctionServer.PORT).
     *
     * @return true nếu kết nối thành công
     */
    public boolean connect() {
        return connect("localhost", AuctionServer.PORT); // localhost:9999
    }

    /**
     * Kiểm tra trạng thái kết nối thực tế.
     *
     * <p>Kiểm tra cả 3 điều kiện:
     * <ul>
     *   <li>{@code connected} — cờ trạng thái (set false khi IOException)</li>
     *   <li>{@code rpcSocket != null} — socket đã được tạo</li>
     *   <li>{@code !rpcSocket.isClosed()} — socket chưa bị đóng</li>
     * </ul>
     * </p>
     *
     * @return true nếu đang kết nối và socket còn hoạt động
     */
    public boolean isConnected() {
        return connected && rpcSocket != null && !rpcSocket.isClosed();
    }

    /**
     * Khởi động thread daemon lắng nghe Message push từ Server.
     *
     * <p><b>Vòng lặp đọc:</b> Liên tục readObject() từ pushIn.
     * Khi nhận Message, phân phát đến tất cả listener đã đăng ký.
     * Nếu server ngắt → EOFException/SocketException → thoát vòng lặp → connected=false.</p>
     *
     * <p><b>Daemon thread:</b> Tự tắt khi JavaFX thread tắt → không cần cleanup thủ công.</p>
     *
     * <p><b>Dispatch đến listeners:</b> Mỗi listener là Consumer&lt;Message&gt;.
     * CopyOnWriteArrayList đảm bảo an toàn khi add/remove listener
     * trong khi push-listener đang iterate.</p>
     */
    private void startPushListener() {
        Thread t = new Thread(() -> {
            System.out.println("[Client] Push listener started.");
            while (isConnected()) {
                try {
                    Object obj = pushIn.readObject(); // BLOCKING: đợi Message từ server

                    // Pattern matching: chỉ xử lý nếu là Message
                    if (obj instanceof Message msg) {
                        System.out.println("[Client] Push Message: " + msg.getType());
                        // Phân phát đến tất cả listener đã đăng ký (ví dụ: BiddingRoomController)
                        for (Consumer<Message> l : messageListeners) l.accept(msg);
                    }
                } catch (EOFException | java.net.SocketException e) {
                    // Server ngắt kết nối hoặc push socket bị đóng
                    System.out.println("[Client] Push socket closed.");
                    connected = false; // Chuyển sang LOCAL mode
                    break; // Thoát vòng lặp — thread kết thúc
                } catch (IOException | ClassNotFoundException e) {
                    // Lỗi đọc nhưng vẫn còn kết nối → log và tiếp tục
                    if (isConnected())
                        System.err.println("[Client] Push read error: " + e.getMessage());
                }
            }
        }, "push-listener"); // Đặt tên thread để debug
        t.setDaemon(true); // Daemon: tự tắt khi app đóng
        t.start();
    }

    /**
     * Gửi Request đến server và nhận Response (đồng bộ, thread-safe).
     *
     * <p>{@code synchronized}: Chỉ 1 thread dùng RPC socket tại 1 thời điểm.
     * Nếu không synchronized, 2 controller gọi sendRequest() đồng thời →
     * 2 Response trộn lẫn → mỗi controller nhận Response sai.</p>
     *
     * <p>{@code reset()} sau khi ghi: Xóa object cache của OOS.
     * Không reset → OOS gửi "same as before" thay vì object mới →
     * server nhận object cũ. Reset() bắt buộc khi gửi object nhiều lần.</p>
     *
     * @param req Request cần gửi lên server
     * @return Response từ server, hoặc Response lỗi 503 nếu IOException
     */
    private synchronized Response sendRequest(Request req) {
        try {
            rpcOut.writeObject(req); // Serialize Request → byte stream → TCP
            rpcOut.flush();          // Đẩy buffer ra socket
            rpcOut.reset();          // Xóa cache (quan trọng khi gửi object nhiều lần)

            Object resp = rpcIn.readObject(); // BLOCKING: đợi Response từ server
            if (resp instanceof Response r) return r; // Trả về Response nếu đúng kiểu
            return Response.error("Response không hợp lệ"); // Kiểu không đúng
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("[Client] RPC error: " + e.getMessage());
            connected = false; // Đánh dấu mất kết nối → lần sau LOCAL mode
            return Response.error("Mất kết nối Server: " + e.getMessage(), 503); // 503 Service Unavailable
        }
    }

    // ═══════════════════════════════════════════════════════
    // Public API — các controller gọi những method này
    // ═══════════════════════════════════════════════════════

    /**
     * Đăng nhập vào hệ thống.
     *
     * <p>NETWORK mode: tạo Request LOGIN, gửi qua RPC, nhận Response.
     * LOCAL mode: gọi AuthService.login() trực tiếp.</p>
     *
     * @param username Tên đăng nhập
     * @param password Mật khẩu plain text
     * @param role     Vai trò: BIDDER, SELLER, hoặc ADMIN
     * @return Response thành công kèm User object, hoặc lỗi 401
     */
    public Response login(String username, String password, UserRole role) {
        if (isConnected()) {
            Request req = new Request(RequestType.LOGIN);
            req.addParam("username", username);  // Tên đăng nhập
            req.addParam("password", password);  // Mật khẩu (server sẽ hash để kiểm tra)
            req.addParam("role", role.name());   // "BIDDER", "SELLER", hoặc "ADMIN"
            return sendRequest(req);             // Gửi và chờ Response
        }
        // LOCAL mode: gọi trực tiếp không qua network
        try {
            User u = localAuthService.login(username, password, role);
            return Response.ok("Đăng nhập thành công", u); // Trả User object
        } catch (Exception e) {
            return Response.error(e.getMessage(), 401); // 401 Unauthorized
        }
    }

    /**
     * Đăng ký tài khoản mới (BIDDER hoặc SELLER).
     *
     * @param firstName Họ
     * @param lastName  Tên
     * @param email     Email
     * @param username  Tên đăng nhập (phải chưa tồn tại)
     * @param password  Mật khẩu plain text (sẽ được hash SHA-256)
     * @param role      BIDDER hoặc SELLER (Admin không đăng ký qua form)
     * @return Response thành công, hoặc lỗi nếu username đã tồn tại
     */
    public Response register(String firstName, String lastName, String email,
                             String username, String password, UserRole role) {
        if (isConnected()) {
            Request req = new Request(RequestType.REGISTER);
            req.addParam("firstName", firstName);
            req.addParam("lastName",  lastName);
            req.addParam("email",     email);
            req.addParam("username",  username);
            req.addParam("password",  password);  // Gửi plain text — server hash
            req.addParam("role",      role.name()); // "BIDDER" hoặc "SELLER"
            return sendRequest(req);
        }
        // LOCAL mode
        try {
            localAuthService.register(firstName, lastName, email, username, password, role, "", "");
            return Response.ok("Đăng ký thành công");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá.
     *
     * <p>Pattern matching với instanceof: {@code res.getData() instanceof List<?> list}
     * vừa kiểm tra kiểu vừa gán vào biến list — gọn hơn cast rõ ràng.</p>
     *
     * @return List&lt;dto.Auction&gt; — rỗng nếu lỗi hoặc không có dữ liệu
     */
    @SuppressWarnings("unchecked") // Cần cast (List<Auction>) — compiler không kiểm tra generic runtime
    public List<Auction> getAllAuctions() {
        if (isConnected()) {
            Response res = sendRequest(new Request(RequestType.GET_AUCTIONS));
            // Kiểm tra response hợp lệ và data là List
            if (res != null && res.isSuccess() && res.getData() instanceof List<?> list)
                return (List<Auction>) list; // Ép kiểu List<Auction>
            return new ArrayList<>(); // Fallback rỗng nếu lỗi
        }
        return localAuctionService.getAllAuctions(); // LOCAL mode
    }

    /**
     * Lấy chi tiết 1 phiên đấu giá theo ID.
     * Đồng thời server đánh dấu client đang xem phiên này (để push BID_UPDATE).
     *
     * @param auctionId UUID của phiên cần lấy
     * @return dto.Auction nếu tìm thấy, null nếu không
     */
    public Auction getAuctionById(String auctionId) {
        if (isConnected()) {
            Request req = new Request(RequestType.GET_AUCTION_DETAILS);
            req.addParam("auctionId", auctionId); // UUID phiên
            Response res = sendRequest(req);
            // Pattern matching: kiểm tra và cast cùng lúc
            if (res != null && res.isSuccess() && res.getData() instanceof Auction a) return a;
            return null; // Không tìm thấy
        }
        return localAuctionService.getAuctionById(auctionId); // LOCAL mode
    }

    /**
     * Đặt giá cho phiên đấu giá — trả về boolean (đơn giản).
     * Wrapper của placeBidResponse() chỉ quan tâm thành công/thất bại.
     *
     * @param auctionId UUID phiên đấu giá
     * @param bidderId  UUID người đặt giá
     * @param amount    Số tiền đặt giá (phải > giá hiện tại)
     * @return true nếu đặt giá thành công
     */
    public boolean placeBid(String auctionId, String bidderId, double amount) {
        Response res = placeBidResponse(auctionId, bidderId, amount); // Gọi phiên bản đầy đủ
        return res != null && res.isSuccess();
    }

    /**
     * Đặt giá cho phiên đấu giá — trả về Response đầy đủ (kèm Auction mới nhất).
     * Dùng khi UI cần cả thông điệp lỗi và dữ liệu cập nhật.
     *
     * @param auctionId UUID phiên đấu giá
     * @param bidderId  UUID người đặt giá
     * @param amount    Số tiền đặt giá
     * @return Response thành công kèm Auction đã cập nhật giá, hoặc lỗi
     */
    public Response placeBidResponse(String auctionId, String bidderId, double amount) {
        if (isConnected()) {
            Request req = new Request(RequestType.PLACE_BID);
            req.addParam("auctionId", auctionId); // Phiên cần đặt giá
            req.addParam("amount",    amount);     // Số tiền
            req.setUserId(bidderId);               // BidderId — server dùng để ghi vào DB
            return sendRequest(req);
        }
        // LOCAL mode: gọi trực tiếp, tự broadcast (không qua server)
        try {
            boolean ok = localAuctionService.placeBid(auctionId, bidderId, amount);
            if (!ok) return Response.error("Giá phải cao hơn giá hiện tại.");
            Auction updated = localAuctionService.getAuctionById(auctionId);
            return Response.ok("Đặt giá thành công!", updated);
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Tạo phiên đấu giá mới cho 1 sản phẩm.
     *
     * @param itemId        UUID sản phẩm đưa ra đấu giá
     * @param durationHours Thời gian phiên (giờ) — server tính endTime = now + duration
     * @return dto.Auction vừa tạo, hoặc null nếu thất bại
     */
    public Auction createAuction(String itemId, int durationHours) {
        if (isConnected()) {
            Request req = new Request(RequestType.CREATE_AUCTION);
            req.addParam("itemId",        itemId);        // UUID sản phẩm
            req.addParam("durationHours", durationHours); // Thời gian (int)
            Response res = sendRequest(req);
            if (res != null && res.isSuccess() && res.getData() instanceof Auction a) return a;
            return null;
        }
        return localAuctionService.createAuction(itemId, durationHours); // LOCAL mode
    }

    /**
     * Cập nhật thông tin cá nhân qua network (đang kết nối server).
     *
     * <p>Chỉ thêm param nếu != null để server dùng giá trị cũ cho những field không gửi.</p>
     *
     * @param fullName    Họ tên mới (null = giữ nguyên)
     * @param email       Email mới (null = giữ nguyên)
     * @param oldPassword Mật khẩu hiện tại (null = không đổi mật khẩu)
     * @param newPassword Mật khẩu mới (null = không đổi mật khẩu)
     * @return Response thành công kèm User đã cập nhật, hoặc lỗi
     */
    public Response updateProfile(String fullName, String email,
                                  String oldPassword, String newPassword) {
        if (isConnected()) {
            Request req = new Request(RequestType.UPDATE_PROFILE);
            if (fullName    != null) req.addParam("fullName",    fullName);    // Chỉ gửi nếu có
            if (email       != null) req.addParam("email",       email);
            if (oldPassword != null) req.addParam("oldPassword", oldPassword); // Cần khi đổi mật khẩu
            if (newPassword != null) req.addParam("newPassword", newPassword); // Mật khẩu mới
            return sendRequest(req);
        }
        return Response.error("Không thể kết nối server"); // LOCAL mode không hỗ trợ updateProfile 4-arg
    }

    /**
     * Cập nhật thông tin cá nhân ở LOCAL mode (truyền userId trực tiếp).
     *
     * <p>Khi kết nối server: ủy quyền cho updateProfile(4 tham số) — server tự lấy userId từ session.
     * Khi LOCAL: cần userId vì không có session server, gọi trực tiếp UserRepository.</p>
     *
     * @param userId      UUID người dùng cần cập nhật
     * @param fullName    Họ tên mới
     * @param email       Email mới
     * @param oldPassword Mật khẩu hiện tại (null = không đổi)
     * @param newPassword Mật khẩu mới (null = không đổi)
     * @return Response thành công hoặc lỗi
     */
    public Response updateProfile(String userId, String fullName, String email,
                                  String oldPassword, String newPassword) {
        // Nếu đang kết nối server → dùng phiên bản network (userId từ session)
        if (isConnected()) return updateProfile(fullName, email, oldPassword, newPassword);

        // LOCAL mode: gọi trực tiếp repository với userId
        UserRepository repo = new UserRepository();

        // Đổi mật khẩu nếu có newPassword
        if (newPassword != null && !newPassword.isBlank()) {
            // changePassword: hash oldPassword, so sánh với DB, cập nhật nếu đúng
            if (oldPassword == null || !repo.changePassword(userId, oldPassword, newPassword))
                return Response.error("Mật khẩu hiện tại không đúng");
        }

        // Cập nhật fullName và email
        boolean ok = repo.updateProfile(userId, fullName, email);
        return ok ? Response.ok("Cập nhật thành công") : Response.error("Cập nhật thất bại");
    }

    /**
     * Lưu (hoặc cập nhật) cấu hình auto-bid cho một phiên.
     *
     * <p>NETWORK mode: gửi SET_AUTO_BID Request → server UPSERT vào auto_bids + khởi auto-bid engine.
     * LOCAL mode: gọi AutoBidRepository.save() trực tiếp (UPSERT).</p>
     *
     * @param auctionId UUID phiên đấu giá
     * @param bidderId  UUID bidder đặt auto-bid
     * @param maxBid    Giá tối đa (hệ thống không đặt vượt)
     * @param increment Bước tăng giá mỗi lần auto-bid kích hoạt
     * @return true nếu lưu thành công
     */
    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        if (isConnected()) {
            Request req = new Request(RequestType.SET_AUTO_BID);
            req.addParam("auctionId", auctionId); // Phiên đấu giá
            req.addParam("maxBid",    maxBid);    // Giá tối đa
            req.addParam("increment", increment); // Bước tăng
            req.setUserId(bidderId);              // BidderId — server lấy từ đây
            Response res = sendRequest(req);
            return res != null && res.isSuccess();
        }
        // LOCAL mode: UPSERT trực tiếp vào DB (INSERT ... ON DUPLICATE KEY UPDATE)
        return new com.bidvault.repository.AutoBidRepository()
                .save(auctionId, bidderId, maxBid, increment);
    }

    /**
     * Đăng ký listener nhận Message push realtime từ server.
     *
     * <p>Controller gọi khi hiển thị màn hình (initialize hoặc onNavigate):
     * <pre>
     *   Consumer&lt;Message&gt; listener = msg -> Platform.runLater(() -> handleMessage(msg));
     *   ServerClient.getInstance().addMessageListener(listener);
     * </pre>
     * </p>
     *
     * <p>Nhớ gọi removeMessageListener() khi rời màn hình để tránh memory leak.</p>
     *
     * @param listener Consumer nhận và xử lý Message
     */
    public void addMessageListener(Consumer<Message> listener) {
        messageListeners.add(listener); // CopyOnWriteArrayList — thread-safe
    }

    /**
     * Hủy đăng ký listener nhận Message push.
     * Gọi khi controller bị destroy hoặc navigate sang trang khác.
     *
     * @param listener Consumer cần gỡ bỏ
     */
    public void removeMessageListener(Consumer<Message> listener) {
        messageListeners.remove(listener); // CopyOnWriteArrayList — thread-safe
    }

    /**
     * Ngắt kết nối khỏi server và đóng tất cả resource.
     *
     * <p>Được gọi khi user đóng ứng dụng (stage.setOnCloseRequest).
     * Sau khi disconnect(), isConnected() = false → LOCAL mode cho các lệnh tiếp theo.</p>
     */
    public void disconnect() {
        connected = false; // Báo hiệu push-listener thread thoát vòng lặp
        // Đóng từng resource riêng biệt — 1 lỗi không block các close còn lại
        try { if (rpcIn      != null) rpcIn.close();      } catch (IOException ignored) {}
        try { if (rpcOut     != null) rpcOut.close();     } catch (IOException ignored) {}
        try { if (rpcSocket  != null) rpcSocket.close();  } catch (IOException ignored) {}
        try { if (pushIn     != null) pushIn.close();     } catch (IOException ignored) {}
        try { if (pushSocket != null) pushSocket.close(); } catch (IOException ignored) {}
        System.out.println("[Client] Đã ngắt kết nối.");
    }
}
