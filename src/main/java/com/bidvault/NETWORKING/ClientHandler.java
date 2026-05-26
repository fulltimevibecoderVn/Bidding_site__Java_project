package com.bidvault.NETWORKING;

import com.bidvault.AUCTION_CORE.AuctionObserver;
import com.bidvault.AUCTION_CORE.BidEvent;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.UserRepository;
import com.bidvault.ITEM_HIERACHY.Art;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import com.bidvault.ITEM_HIERACHY.Vehicle;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.model.Auction;
import com.bidvault.service.AuctionService;
import com.bidvault.service.AuthService;

import java.io.*;
import java.net.Socket;
import java.util.List;

/**
 * Xử lý toàn bộ giao tiếp với một client kết nối đến server.
 *
 * <p>Mỗi client được quản lý bởi một instance {@code ClientHandler} riêng, chạy trên thread daemon độc lập.
 * Handler duy trì hai kênh giao tiếp:</p>
 * <ul>
 *   <li><b>rpcSocket</b>: đọc {@link Request} từ client, xử lý và gửi lại {@link Response} (đồng bộ).</li>
 *   <li><b>pushSocket</b>: chỉ gửi {@link Message} xuống client theo thời gian thực (không nhận).</li>
 * </ul>
 *
 * <p>Handler cũng implement {@link AuctionObserver} để nhận sự kiện đấu giá từ lõi hệ thống
 * và tự động push Message đến client đang theo dõi phiên đó.</p>
 *
 * @see AuctionServer
 * @see Request
 * @see Response
 * @see Message
 */
public class ClientHandler implements Runnable, AuctionObserver {

    // ── RPC socket ───────────────────────────────────────────────

    /** Socket dùng cho kênh RPC (Request/Response đồng bộ). */
    private final Socket         rpcSocket;

    /** Luồng đọc object từ RPC socket. */
    private ObjectInputStream    rpcIn;

    /** Luồng ghi object ra RPC socket. */
    private ObjectOutputStream   rpcOut;

    // ── Push socket (được set sau bởi AuctionServer) ─────────────

    /**
     * Socket dùng để push Message realtime xuống client.
     * Được gán bởi {@link AuctionServer#acceptPushConnections()} sau khi client kết nối cổng push.
     */
    private Socket               pushSocket;

    /** Luồng ghi object ra push socket. */
    private ObjectOutputStream   pushOut;

    /** Tham chiếu đến server để broadcast và gọi removeClient khi ngắt kết nối. */
    private final AuctionServer  server;

    /** Địa chỉ IP của client, dùng để ghép push socket. */
    private final String         clientIp;

    // ── Services ─────────────────────────────────────────────────

    /** Service xử lý nghiệp vụ đấu giá. */
    private final AuctionService auctionService = AuctionService.getInstance();

    /** Service xử lý xác thực và đăng ký tài khoản. */
    private final AuthService    authService    = AuthService.getInstance();

    /** Repository thao tác CRUD sản phẩm với cơ sở dữ liệu. */
    private final ItemRepository itemRepo       = new ItemRepository();

    /** Repository thao tác CRUD người dùng với cơ sở dữ liệu. */
    private final UserRepository userRepo       = new UserRepository();

    /** Người dùng hiện đang đăng nhập trên kết nối này, {@code null} nếu chưa đăng nhập. */
    private User   currentUser;

    /** ID phiên đấu giá client đang theo dõi, dùng để lọc push Message. */
    private String watchingAuctionId;

    /**
     * Khởi tạo ClientHandler với RPC socket và tham chiếu đến server.
     *
     * @param rpcSocket Socket RPC vừa được chấp nhận từ {@link AuctionServer}
     * @param server    Server quản lý danh sách client và broadcast
     */
    public ClientHandler(Socket rpcSocket, AuctionServer server) {
        this.rpcSocket = rpcSocket;
        this.server    = server;
        this.clientIp  = rpcSocket.getInetAddress().getHostAddress();
    }

    /**
     * Trả về địa chỉ IP của client.
     *
     * @return Chuỗi địa chỉ IP dạng {@code "x.x.x.x"}
     */
    public String  getClientIp()   { return clientIp; }

    /**
     * Kiểm tra push socket đã được gán chưa.
     *
     * @return {@code true} nếu push socket đã sẵn sàng
     */
    public boolean hasPushSocket() { return pushSocket != null; }

    /**
     * Gán push socket và khởi tạo luồng ghi ({@code pushOut}).
     *
     * <p>Được gọi bởi {@link AuctionServer} khi client kết nối cổng push.
     * Phương thức được {@code synchronized} để tránh race condition khi nhiều thread truy cập.</p>
     *
     * @param pushSocket Socket push vừa kết nối từ client
     */
    public synchronized void setPushSocket(Socket pushSocket) {
        this.pushSocket = pushSocket;
        try {
            this.pushOut = new ObjectOutputStream(pushSocket.getOutputStream());
            this.pushOut.flush();
            System.out.println("[Handler] Push socket ready cho: " + clientIp);
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi init pushOut: " + e.getMessage());
        }
    }

    /**
     * Vòng lặp chính của handler: đọc {@link Request} từ RPC socket và gửi {@link Response}.
     *
     * <p>Khởi tạo stream RPC, sau đó liên tục đọc object từ socket.
     * Kết thúc khi socket đóng hoặc client ngắt kết nối ({@link EOFException} / {@link java.net.SocketException}).</p>
     */
    @Override
    public void run() {
        try {
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush();
            rpcIn  = new ObjectInputStream(rpcSocket.getInputStream());

            while (!rpcSocket.isClosed()) {
                try {
                    Object obj = rpcIn.readObject();
                    if (obj instanceof Request req) {
                        Response res = handleRequest(req);
                        sendRpcResponse(res);
                    }
                } catch (EOFException | java.net.SocketException e) {
                    break;
                } catch (ClassNotFoundException e) {
                    sendRpcResponse(Response.error("Dữ liệu không hợp lệ"));
                }
            }
        } catch (IOException e) {
            System.err.println("[Handler] IO error: " + e.getMessage());
        } finally {
            cleanup();
        }
    }

    /**
     * Điều phối {@link Request} đến handler tương ứng theo {@link RequestType}.
     *
     * @param req Request nhận được từ client
     * @return Response kết quả sau khi xử lý
     */
    private Response handleRequest(Request req) {
        System.out.println("[Handler] " + req.getType()
                + " từ " + (currentUser != null ? currentUser.getUsername() : "anonymous"));
        return switch (req.getType()) {
            case LOGIN               -> handleLogin(req);
            case REGISTER            -> handleRegister(req);
            case LOGOUT              -> handleLogout();
            case GET_AUCTIONS        -> handleGetAuctions();
            case GET_AUCTION_DETAILS -> handleGetAuctionDetails(req);
            case PLACE_BID           -> handlePlaceBid(req);
            case CREATE_ITEM         -> handleCreateItem(req);
            case UPDATE_ITEM         -> handleUpdateItem(req);
            case DELETE_ITEM         -> handleDeleteItem(req);
            case GET_ITEMS           -> handleGetItems();
            case CREATE_AUCTION      -> handleCreateAuction(req);
            case GET_PROFILE         -> handleGetProfile();
            case UPDATE_PROFILE      -> handleUpdateProfile(req);
            case SET_AUTO_BID        -> handleSetAutoBid(req);
            default                  -> Response.error("Request không hỗ trợ", 400);
        };
    }

    /**
     * Xử lý yêu cầu đăng nhập.
     *
     * @param req Request chứa các param: {@code username}, {@code password}, {@code role}
     * @return Response thành công kèm đối tượng {@link User}, hoặc lỗi 401
     */
    private Response handleLogin(Request req) {
        try {
            String username = (String) req.getParam("username");
            String password = (String) req.getParam("password");
            UserRole role   = UserRole.valueOf((String) req.getParam("role"));
            currentUser = authService.login(username, password, role);
            return Response.ok("Đăng nhập thành công", currentUser);
        } catch (Exception e) { return Response.error(e.getMessage(), 401); }
    }

    /**
     * Xử lý yêu cầu đăng ký tài khoản mới.
     *
     * @param req Request chứa các param: {@code firstName}, {@code lastName}, {@code email},
     *            {@code username}, {@code password}, {@code role}
     * @return Response thành công hoặc lỗi nếu username đã tồn tại
     */
    private Response handleRegister(Request req) {
        try {
            authService.register(
                    (String) req.getParam("firstName"), (String) req.getParam("lastName"),
                    (String) req.getParam("email"),     (String) req.getParam("username"),
                    (String) req.getParam("password"),
                    UserRole.valueOf((String) req.getParam("role")), "", "");
            return Response.ok("Đăng ký thành công");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu đăng xuất: xóa trạng thái đăng nhập và phiên theo dõi.
     *
     * @return Response thông báo đã đăng xuất
     */
    private Response handleLogout() {
        currentUser = null;
        watchingAuctionId = null;
        return Response.ok("Đã đăng xuất");
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá.
     *
     * @return Response thành công chứa {@code List<Auction>}, hoặc lỗi
     */
    private Response handleGetAuctions() {
        try {
            List<Auction> list = auctionService.getAllAuctions();
            return Response.ok("OK", (java.io.Serializable) list);
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Lấy chi tiết một phiên đấu giá và đánh dấu client đang theo dõi phiên đó.
     *
     * @param req Request chứa param {@code auctionId}
     * @return Response thành công chứa {@link Auction}, hoặc lỗi 404
     */
    private Response handleGetAuctionDetails(Request req) {
        try {
            String id = (String) req.getParam("auctionId");
            watchingAuctionId = id;
            Auction a = auctionService.getAuctionById(id);
            return a != null ? Response.ok("OK", a) : Response.error("Không tìm thấy", 404);
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu đặt giá cho một phiên đấu giá.
     *
     * <p>Sau khi đặt giá thành công, tra username của bidder và broadcast
     * {@link MessageType#BID_UPDATE} đến toàn bộ client.</p>
     *
     * @param req Request chứa các param: {@code auctionId}, {@code amount}; userId trong header
     * @return Response thành công kèm {@link Auction} đã cập nhật, hoặc lỗi
     */
    private Response handlePlaceBid(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId");
            double amount    = ((Number) req.getParam("amount")).doubleValue();
            String bidderId  = req.getUserId() != null ? req.getUserId() : currentUser.getId();

            boolean ok = auctionService.placeBid(auctionId, bidderId, amount);
            if (!ok) return Response.error("Giá phải cao hơn giá hiện tại.");

            // Tra username để client hiển thị đúng tên người đặt giá
            com.bidvault.USER_HIERACHY.User bidder = userRepo.findById(bidderId);
            String bidderName = (bidder != null && bidder.getUsername() != null)
                    ? bidder.getUsername() : bidderId;

            Auction updated = auctionService.getAuctionById(auctionId);
            server.broadcast(new Message(MessageType.BID_UPDATE, updated, bidderName));

            return Response.ok("Đặt giá thành công!", updated);
        } catch (Exception e) { return Response.error("Lỗi: " + e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu tạo sản phẩm mới.
     *
     * <p>Loại sản phẩm ({@link Electronics}, {@link Art}, {@link Vehicle}) được xác định
     * theo {@link ItemCategory}. Các tham số đặc thù theo loại ({@code brand}, {@code artist},
     * {@code make}) được đọc từ Request với giá trị mặc định "Không rõ" nếu thiếu.</p>
     *
     * @param req Request chứa các param: {@code name}, {@code description}, {@code startPrice},
     *            {@code category}, và các tham số đặc thù theo loại
     * @return Response thành công kèm {@link Item} đã lưu, hoặc lỗi
     */
    private Response handleCreateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String name       = (String) req.getParam("name");
            String desc       = (String) req.getParam("description");
            double startPrice = ((Number) req.getParam("startPrice")).doubleValue();
            ItemCategory cat  = ItemCategory.valueOf((String) req.getParam("category"));

            String brand  = getStringParam(req, "brand",  "Không rõ");
            String artist = getStringParam(req, "artist", "Không rõ");
            String make   = getStringParam(req, "make",   "Không rõ");

            Item item = switch (cat) {
                case ELECTRONICS -> new Electronics(null, name, startPrice, brand);
                case ART         -> new Art(null, name, startPrice, artist);
                case VEHICLE     -> new Vehicle(null, name, startPrice, make);
                default          -> new Electronics(null, name, startPrice, brand);
            };
            item.setDescription(desc != null ? desc : "");
            item.setSellerId(currentUser.getId());

            Item saved = itemRepo.save(item);
            return saved != null ? Response.ok("Tạo sản phẩm thành công", saved)
                    : Response.error("Lưu thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu cập nhật thông tin sản phẩm.
     *
     * @param req Request chứa param {@code item} là đối tượng {@link Item} đã sửa
     * @return Response thành công hoặc lỗi
     */
    private Response handleUpdateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            Item item = (Item) req.getParam("item");
            return itemRepo.update(item) ? Response.ok("Cập nhật thành công")
                    : Response.error("Cập nhật thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu xóa sản phẩm theo ID.
     *
     * @param req Request chứa param {@code itemId}
     * @return Response thành công hoặc lỗi
     */
    private Response handleDeleteItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String id = (String) req.getParam("itemId");
            return itemRepo.delete(id) ? Response.ok("Xóa thành công")
                    : Response.error("Xóa thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Lấy danh sách sản phẩm của người dùng hiện tại (theo sellerId).
     *
     * @return Response thành công chứa {@code List<Item>}, hoặc lỗi
     */
    private Response handleGetItems() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            return Response.ok("OK", (java.io.Serializable) itemRepo.findBySeller(currentUser.getId()));
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Xử lý yêu cầu tạo phiên đấu giá mới cho một sản phẩm.
     *
     * @param req Request chứa các param: {@code itemId}, {@code durationHours}
     * @return Response thành công kèm {@link Auction} vừa tạo, hoặc lỗi
     */
    private Response handleCreateAuction(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String itemId        = (String) req.getParam("itemId");
            int    durationHours = ((Number) req.getParam("durationHours")).intValue();
            Auction a = auctionService.createAuction(itemId, durationHours);
            return a != null ? Response.ok("Tạo phiên thành công", a)
                    : Response.error("Tạo phiên thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    /**
     * Trả về thông tin người dùng hiện đang đăng nhập.
     *
     * @return Response thành công chứa đối tượng {@link User}, hoặc lỗi 401
     */
    private Response handleGetProfile() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        return Response.ok("OK", currentUser);
    }

    /**
     * Gửi {@link Response} qua RPC socket (đồng bộ, thread-safe).
     *
     * @param response Response cần gửi về cho client
     */
    public synchronized void sendRpcResponse(Response response) {
        try {
            rpcOut.writeObject(response);
            rpcOut.flush();
            rpcOut.reset();
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi gửi RPC Response: " + e.getMessage());
        }
    }

    /**
     * Gửi {@link Message} push qua push socket (realtime, thread-safe).
     *
     * <p>Bỏ qua nếu push socket chưa sẵn sàng.</p>
     *
     * @param message Message cần push xuống client
     */
    public synchronized void sendPushMessage(Message message) {
        if (pushOut == null) return;
        try {
            pushOut.writeObject(message);
            pushOut.flush();
            pushOut.reset();
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi push Message: " + e.getMessage());
        }
    }

    /**
     * Callback khi có giá mới được đặt trong phiên client đang theo dõi.
     *
     * @param event Sự kiện bid chứa thông tin phiên và giao dịch
     */
    @Override
    public void onBidPlaced(BidEvent event) {
        if (watchingAuctionId != null && watchingAuctionId.equals(event.getAuctionId()))
            sendPushMessage(new Message(MessageType.BID_UPDATE, event,
                    event.getTransaction().getBidderId()));
    }

    /**
     * Callback khi trạng thái phiên đấu giá thay đổi (OPEN → RUNNING → FINISHED).
     *
     * @param auction   Phiên đấu giá bị thay đổi trạng thái
     * @param newStatus Trạng thái mới của phiên
     */
    @Override
    public void onAuctionStatusChanged(
            com.bidvault.AUCTION_CORE.Auction auction,
            com.bidvault.AUCTION_CORE.AuctionStatus newStatus) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId()))
            sendPushMessage(new Message(MessageType.AUCTION_STATUS_CHANGE,
                    auction.getId() + ":" + newStatus.name(), null));
    }

    /**
     * Callback khi phiên đấu giá được gia hạn thêm thời gian.
     *
     * @param auction      Phiên đấu giá được gia hạn
     * @param extraSeconds Số giây gia hạn thêm
     */
    @Override
    public void onAuctionExtended(
            com.bidvault.AUCTION_CORE.Auction auction, int extraSeconds) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId()))
            sendPushMessage(new Message(MessageType.SYSTEM_MESSAGE,
                    "EXTENDED:" + extraSeconds, null));
    }

    /**
     * Xử lý yêu cầu cập nhật thông tin cá nhân (fullName, email) và tuỳ chọn đổi mật khẩu.
     *
     * <p>Nếu client truyền {@code newPassword}, phải cung cấp {@code oldPassword} hợp lệ.
     * Sau khi cập nhật DB, đồng bộ lại object {@code currentUser} trong memory.</p>
     *
     * @param req Request chứa các param: {@code fullName}, {@code email},
     *            {@code oldPassword} (tuỳ chọn), {@code newPassword} (tuỳ chọn)
     * @return Response thành công kèm {@link User} đã cập nhật, hoặc lỗi
     */
    private Response handleUpdateProfile(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String fullName    = getStringParam(req, "fullName",    currentUser.getFullName());
            String email       = getStringParam(req, "email",       currentUser.getEmail());
            String oldPassword = getStringParam(req, "oldPassword", null);
            String newPassword = getStringParam(req, "newPassword", null);

            UserRepository userRepo = new UserRepository();

            if (newPassword != null && !newPassword.isBlank()) {
                if (oldPassword == null || oldPassword.isBlank())
                    return Response.error("Vui lòng nhập mật khẩu hiện tại");
                boolean changed = userRepo.changePassword(currentUser.getId(), oldPassword, newPassword);
                if (!changed) return Response.error("Mật khẩu hiện tại không đúng");
            }

            boolean updated = userRepo.updateProfile(currentUser.getId(), fullName, email);
            if (!updated) return Response.error("Cập nhật thất bại");

            // Đồng bộ lại object User trong memory sau khi DB cập nhật thành công
            currentUser.setFullName(fullName);
            currentUser.setEmail(email);

            // Broadcast để Admin nhận thông báo ai đã thay đổi thông tin cá nhân
            server.broadcast(new Message(MessageType.PROFILE_UPDATED,
                    fullName != null ? fullName : currentUser.getUsername(),
                    currentUser.getUsername()));

            return Response.ok("Cập nhật thành công", currentUser);
        } catch (Exception e) {
            return Response.error("Lỗi cập nhật: " + e.getMessage());
        }
    }

    /**
     * Xử lý yêu cầu cài đặt auto-bid cho phiên đấu giá.
     *
     * @param req Request chứa các param: {@code auctionId}, {@code maxBid}, {@code increment}
     * @return Response thành công hoặc lỗi nếu không lưu được
     */
    private Response handleSetAutoBid(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId");
            double maxBid    = ((Number) req.getParam("maxBid")).doubleValue();
            double increment = ((Number) req.getParam("increment")).doubleValue();

            boolean ok = auctionService.saveAutoBid(
                    auctionId, currentUser.getId(), maxBid, increment);
            return ok ? Response.ok("Auto-bid đã được kích hoạt!")
                    : Response.error("Không thể lưu auto-bid");
        } catch (Exception e) {
            return Response.error("Lỗi auto-bid: " + e.getMessage());
        }
    }

    /**
     * Lấy tham số String từ {@link Request}, trả về {@code defaultValue} nếu tham số null hoặc blank.
     *
     * @param req          Request cần trích xuất tham số
     * @param key          Tên tham số
     * @param defaultValue Giá trị mặc định khi tham số không hợp lệ
     * @return Giá trị tham số hoặc {@code defaultValue}
     */
    private String getStringParam(Request req, String key, String defaultValue) {
        Object val = req.getParam(key);
        if (val instanceof String s && !s.isBlank()) return s;
        return defaultValue;
    }

    /**
     * Đóng tất cả stream và socket, xóa handler khỏi danh sách client của server.
     *
     * <p>Được gọi trong khối {@code finally} của {@link #run()} khi kết nối kết thúc.</p>
     */
    private void cleanup() {
        try { if (rpcIn     != null) rpcIn.close();               } catch (IOException ignored) {}
        try { if (rpcOut    != null) rpcOut.close();              } catch (IOException ignored) {}
        try { if (!rpcSocket.isClosed()) rpcSocket.close();       } catch (IOException ignored) {}
        try { if (pushOut   != null) pushOut.close();             } catch (IOException ignored) {}
        try { if (pushSocket != null) pushSocket.close();         } catch (IOException ignored) {}
        server.removeClient(this);
        System.out.println("[Handler] Cleanup: " + (currentUser != null ? currentUser.getUsername() : clientIp));
    }
}
