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
 * Client-side proxy kết nối đến {@link AuctionServer} qua hai socket riêng biệt.
 *
 * <p>Thiết kế hai kênh giao tiếp:</p>
 * <ul>
 *   <li><b>Socket RPC</b>: gửi {@link Request} và nhận {@link Response} đồng bộ
 *       (login, placeBid, getAuctions...).</li>
 *   <li><b>Socket Push</b>: nhận {@link Message} server chủ động gửi xuống theo thời gian thực
 *       (BID_UPDATE, STATUS_CHANGE...) qua thread daemon.</li>
 * </ul>
 *
 * <p>Tách hai socket tránh xung đột stream giữa {@link #sendRequest(Request)}
 * và thread lắng nghe push. Nếu không kết nối được server, tự động chuyển sang
 * <b>LOCAL mode</b>: gọi trực tiếp {@link AuctionService} và {@link AuthService}
 * mà không qua mạng.</p>
 *
 * <p>Singleton Pattern: truy cập qua {@link #getInstance()}.</p>
 *
 * @see AuctionServer
 * @see Request
 * @see Response
 * @see Message
 */
public class ServerClient {

    // ── Singleton ────────────────────────────────────────────────

    /** Instance duy nhất, volatile để đảm bảo Double-Checked Locking an toàn. */
    private static volatile ServerClient instance;

    /**
     * Lấy instance duy nhất của {@code ServerClient}.
     *
     * @return Instance singleton của {@code ServerClient}
     */
    public static ServerClient getInstance() {
        if (instance == null) {
            synchronized (ServerClient.class) {
                if (instance == null) instance = new ServerClient();
            }
        }
        return instance;
    }

    // ── Socket RPC (Request ↔ Response) ─────────────────────────

    /** Socket kênh RPC — gửi Request và nhận Response đồng bộ. */
    private Socket             rpcSocket;

    /** Luồng ghi object ra RPC socket. */
    private ObjectOutputStream rpcOut;

    /** Luồng đọc object từ RPC socket. */
    private ObjectInputStream  rpcIn;

    // ── Socket Push (Message từ Server) ─────────────────────────

    /** Socket kênh push — nhận Message server chủ động gửi xuống. */
    private Socket            pushSocket;

    /** Luồng đọc object từ push socket. */
    private ObjectInputStream pushIn;

    /** Trạng thái kết nối hiện tại. */
    private boolean connected = false;

    // ── Listener realtime ────────────────────────────────────────

    /**
     * Danh sách listener nhận {@link Message} từ push socket.
     * Dùng {@link CopyOnWriteArrayList} để an toàn khi thêm/xóa listener từ nhiều thread.
     */
    private final List<Consumer<Message>> messageListeners = new CopyOnWriteArrayList<>();

    // ── Local fallback ───────────────────────────────────────────

    /** Service đấu giá dùng cho LOCAL mode khi không kết nối được server. */
    private final AuctionService localAuctionService = AuctionService.getInstance();

    /** Service xác thực dùng cho LOCAL mode khi không kết nối được server. */
    private final AuthService    localAuthService    = AuthService.getInstance();

    /** Constructor private — chỉ tạo qua {@link #getInstance()}. */
    private ServerClient() {}

    /**
     * Kết nối đến server tại địa chỉ và cổng chỉ định.
     *
     * <p>Khởi tạo socket RPC (cổng {@code port}) và socket push (cổng {@code port + 1}),
     * sau đó khởi động thread lắng nghe push. Nếu thất bại, tự chuyển sang LOCAL mode.</p>
     *
     * @param host Địa chỉ IP hoặc hostname của server
     * @param port Cổng RPC của server (push port = port + 1)
     * @return {@code true} nếu kết nối thành công, {@code false} nếu thất bại (LOCAL mode)
     */
    public boolean connect(String host, int port) {
        try {
            rpcSocket = new Socket(host, port);
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush();
            rpcIn  = new ObjectInputStream(rpcSocket.getInputStream());

            pushSocket = new Socket(host, port + 1);
            pushIn = new ObjectInputStream(pushSocket.getInputStream());

            connected = true;
            System.out.println("[Client] Kết nối thành công: " + host + ":" + port);
            startPushListener();
            return true;

        } catch (IOException e) {
            System.out.println("[Client] Không kết nối được → LOCAL mode. (" + e.getMessage() + ")");
            connected = false;
            return false;
        }
    }

    /**
     * Kết nối đến server mặc định ({@code localhost} trên cổng {@link AuctionServer#PORT}).
     *
     * @return {@code true} nếu kết nối thành công
     */
    public boolean connect() { return connect("localhost", AuctionServer.PORT); }

    /**
     * Kiểm tra trạng thái kết nối đến server.
     *
     * @return {@code true} nếu đang kết nối và socket chưa đóng
     */
    public boolean isConnected() {
        return connected && rpcSocket != null && !rpcSocket.isClosed();
    }

    /**
     * Khởi động thread daemon lắng nghe {@link Message} từ push socket.
     *
     * <p>Thread đọc liên tục từ {@code pushIn} và phân phát Message đến tất cả listener đã đăng ký.
     * Tự dừng khi push socket đóng hoặc mất kết nối.</p>
     */
    private void startPushListener() {
        Thread t = new Thread(() -> {
            System.out.println("[Client] Push listener started.");
            while (isConnected()) {
                try {
                    Object obj = pushIn.readObject();
                    if (obj instanceof Message msg) {
                        System.out.println("[Client] Push Message: " + msg.getType());
                        for (Consumer<Message> l : messageListeners) l.accept(msg);
                    }
                } catch (EOFException | java.net.SocketException e) {
                    System.out.println("[Client] Push socket closed.");
                    connected = false;
                    break;
                } catch (IOException | ClassNotFoundException e) {
                    if (isConnected())
                        System.err.println("[Client] Push read error: " + e.getMessage());
                }
            }
        }, "push-listener");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Gửi {@link Request} đến server và chờ {@link Response} (đồng bộ, thread-safe).
     *
     * <p>{@code synchronized} đảm bảo chỉ một thread dùng RPC socket tại một thời điểm,
     * tránh xen lẫn giữa các lệnh gửi đồng thời.</p>
     *
     * @param req Request cần gửi
     * @return Response từ server, hoặc Response lỗi 503 nếu mất kết nối
     */
    private synchronized Response sendRequest(Request req) {
        try {
            rpcOut.writeObject(req);
            rpcOut.flush();
            rpcOut.reset();
            Object resp = rpcIn.readObject();
            if (resp instanceof Response r) return r;
            return Response.error("Response không hợp lệ");
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("[Client] RPC error: " + e.getMessage());
            connected = false;
            return Response.error("Mất kết nối Server: " + e.getMessage(), 503);
        }
    }

    /**
     * Đăng nhập vào hệ thống.
     *
     * <p>Nếu đang kết nối server: gửi Request {@link RequestType#LOGIN}.
     * LOCAL mode: gọi trực tiếp {@link AuthService#login(String, String, UserRole)}.</p>
     *
     * @param username Tên đăng nhập
     * @param password Mật khẩu
     * @param role     Vai trò người dùng
     * @return Response thành công kèm {@link User}, hoặc lỗi 401
     */
    public Response login(String username, String password, UserRole role) {
        if (isConnected()) {
            Request req = new Request(RequestType.LOGIN);
            req.addParam("username", username);
            req.addParam("password", password);
            req.addParam("role", role.name());
            return sendRequest(req);
        }
        try {
            User u = localAuthService.login(username, password, role);
            return Response.ok("Đăng nhập thành công", u);
        } catch (Exception e) { return Response.error(e.getMessage(), 401); }
    }

    /**
     * Đăng ký tài khoản mới.
     *
     * <p>Nếu đang kết nối server: gửi Request {@link RequestType#REGISTER}.
     * LOCAL mode: gọi trực tiếp {@link AuthService#register}.</p>
     *
     * @param firstName Họ của người dùng
     * @param lastName  Tên của người dùng
     * @param email     Địa chỉ email
     * @param username  Tên đăng nhập
     * @param password  Mật khẩu
     * @param role      Vai trò người dùng
     * @return Response thành công hoặc lỗi
     */
    public Response register(String firstName, String lastName, String email,
                             String username, String password, UserRole role) {
        if (isConnected()) {
            Request req = new Request(RequestType.REGISTER);
            req.addParam("firstName", firstName);
            req.addParam("lastName",  lastName);
            req.addParam("email",     email);
            req.addParam("username",  username);
            req.addParam("password",  password);
            req.addParam("role",      role.name());
            return sendRequest(req);
        }
        try {
            localAuthService.register(firstName, lastName, email, username, password, role, "", "");
            return Response.ok("Đăng ký thành công");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá.
     *
     * @return Danh sách {@link Auction}, rỗng nếu có lỗi hoặc không có dữ liệu
     */
    @SuppressWarnings("unchecked")
    public List<Auction> getAllAuctions() {
        if (isConnected()) {
            Response res = sendRequest(new Request(RequestType.GET_AUCTIONS));
            if (res != null && res.isSuccess() && res.getData() instanceof List<?> list)
                return (List<Auction>) list;
            return new ArrayList<>();
        }
        return localAuctionService.getAllAuctions();
    }

    /**
     * Lấy chi tiết một phiên đấu giá theo ID.
     *
     * @param auctionId ID phiên cần lấy
     * @return Đối tượng {@link Auction} nếu tìm thấy, {@code null} nếu không
     */
    public Auction getAuctionById(String auctionId) {
        if (isConnected()) {
            Request req = new Request(RequestType.GET_AUCTION_DETAILS);
            req.addParam("auctionId", auctionId);
            Response res = sendRequest(req);
            if (res != null && res.isSuccess() && res.getData() instanceof Auction a) return a;
            return null;
        }
        return localAuctionService.getAuctionById(auctionId);
    }

    /**
     * Đặt giá cho một phiên đấu giá (trả về boolean).
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    Số tiền đặt giá
     * @return {@code true} nếu đặt giá thành công
     */
    public boolean placeBid(String auctionId, String bidderId, double amount) {
        Response res = placeBidResponse(auctionId, bidderId, amount);
        return res != null && res.isSuccess();
    }

    /**
     * Đặt giá cho một phiên đấu giá (trả về Response đầy đủ).
     *
     * <p>LOCAL mode: tự broadcast không qua server.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    Số tiền đặt giá
     * @return Response thành công kèm {@link Auction} đã cập nhật, hoặc lỗi
     */
    public Response placeBidResponse(String auctionId, String bidderId, double amount) {
        if (isConnected()) {
            Request req = new Request(RequestType.PLACE_BID);
            req.addParam("auctionId", auctionId);
            req.addParam("amount",    amount);
            req.setUserId(bidderId);
            return sendRequest(req);
        }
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
     * Tạo phiên đấu giá mới cho sản phẩm.
     *
     * @param itemId        ID sản phẩm đưa ra đấu giá
     * @param durationHours Thời lượng phiên tính bằng giờ
     * @return {@link Auction} vừa tạo, hoặc {@code null} nếu thất bại
     */
    public Auction createAuction(String itemId, int durationHours) {
        if (isConnected()) {
            Request req = new Request(RequestType.CREATE_AUCTION);
            req.addParam("itemId",        itemId);
            req.addParam("durationHours", durationHours);
            Response res = sendRequest(req);
            if (res != null && res.isSuccess() && res.getData() instanceof Auction a) return a;
            return null;
        }
        return localAuctionService.createAuction(itemId, durationHours);
    }

    /**
     * Cập nhật thông tin cá nhân (fullName, email) và tuỳ chọn đổi mật khẩu.
     *
     * <p>Chỉ dùng khi đang kết nối server. Nếu LOCAL mode, dùng overload
     * {@link #updateProfile(String, String, String, String, String)}.</p>
     *
     * @param fullName    Họ tên đầy đủ mới
     * @param email       Địa chỉ email mới
     * @param oldPassword Mật khẩu hiện tại (null nếu không đổi mật khẩu)
     * @param newPassword Mật khẩu mới (null nếu không đổi)
     * @return Response thành công kèm {@link User} đã cập nhật, hoặc lỗi
     */
    public Response updateProfile(String fullName, String email,
                                  String oldPassword, String newPassword) {
        if (isConnected()) {
            Request req = new Request(RequestType.UPDATE_PROFILE);
            if (fullName    != null) req.addParam("fullName",    fullName);
            if (email       != null) req.addParam("email",       email);
            if (oldPassword != null) req.addParam("oldPassword", oldPassword);
            if (newPassword != null) req.addParam("newPassword", newPassword);
            return sendRequest(req);
        }
        return Response.error("Không thể kết nối server");
    }

    /**
     * Cập nhật thông tin cá nhân ở LOCAL mode (truyền userId trực tiếp).
     *
     * <p>Nếu đang kết nối server, ủy quyền cho
     * {@link #updateProfile(String, String, String, String)}.</p>
     *
     * @param userId      ID người dùng cần cập nhật
     * @param fullName    Họ tên đầy đủ mới
     * @param email       Địa chỉ email mới
     * @param oldPassword Mật khẩu hiện tại (null nếu không đổi)
     * @param newPassword Mật khẩu mới (null nếu không đổi)
     * @return Response thành công hoặc lỗi
     */
    public Response updateProfile(String userId, String fullName, String email,
                                  String oldPassword, String newPassword) {
        if (isConnected()) return updateProfile(fullName, email, oldPassword, newPassword);
        UserRepository repo = new UserRepository();
        if (newPassword != null && !newPassword.isBlank()) {
            if (oldPassword == null || !repo.changePassword(userId, oldPassword, newPassword))
                return Response.error("Mật khẩu hiện tại không đúng");
        }
        boolean ok = repo.updateProfile(userId, fullName, email);
        return ok ? Response.ok("Cập nhật thành công")
                : Response.error("Cập nhật thất bại");
    }

    /**
     * Lưu cài đặt auto-bid cho người dùng trong một phiên đấu giá.
     *
     * <p>Nếu đang kết nối server: gửi Request {@link RequestType#SET_AUTO_BID}.
     * LOCAL mode: lưu trực tiếp vào DB qua {@link com.bidvault.repository.AutoBidRepository}.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người dùng đặt auto-bid
     * @param maxBid    Giá tối đa sẵn sàng trả
     * @param increment Bước tăng giá mỗi lần auto-bid
     * @return {@code true} nếu lưu thành công
     */
    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        if (isConnected()) {
            Request req = new Request(RequestType.SET_AUTO_BID);
            req.addParam("auctionId", auctionId);
            req.addParam("maxBid",    maxBid);
            req.addParam("increment", increment);
            req.setUserId(bidderId);
            Response res = sendRequest(req);
            return res != null && res.isSuccess();
        }
        // LOCAL fallback — lưu thẳng vào DB
        return new com.bidvault.repository.AutoBidRepository()
                .save(auctionId, bidderId, maxBid, increment);
    }

    /**
     * Đăng ký listener nhận {@link Message} push từ server theo thời gian thực.
     *
     * @param listener Consumer xử lý Message nhận được
     */
    public void addMessageListener(Consumer<Message> listener) {
        messageListeners.add(listener);
    }

    /**
     * Hủy đăng ký listener nhận Message push.
     *
     * @param listener Consumer cần gỡ bỏ
     */
    public void removeMessageListener(Consumer<Message> listener) {
        messageListeners.remove(listener);
    }

    /**
     * Ngắt kết nối khỏi server và đóng tất cả socket, stream.
     *
     * <p>Sau khi gọi, {@link #isConnected()} trả về {@code false} và
     * các lệnh tiếp theo sẽ chạy ở LOCAL mode.</p>
     */
    public void disconnect() {
        connected = false;
        try { if (rpcIn     != null) rpcIn.close();     } catch (IOException ignored) {}
        try { if (rpcOut    != null) rpcOut.close();    } catch (IOException ignored) {}
        try { if (rpcSocket != null) rpcSocket.close(); } catch (IOException ignored) {}
        try { if (pushIn    != null) pushIn.close();    } catch (IOException ignored) {}
        try { if (pushSocket != null) pushSocket.close(); } catch (IOException ignored) {}
        System.out.println("[Client] Đã ngắt kết nối.");
    }
}
