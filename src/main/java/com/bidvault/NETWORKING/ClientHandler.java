package com.bidvault.networking;

import com.bidvault.domain.auction.AuctionObserver;
import com.bidvault.domain.auction.BidEvent;
import com.bidvault.repository.ItemRepository;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.item.Art;
import com.bidvault.domain.item.Electronics;
import com.bidvault.domain.item.Item;
import com.bidvault.domain.item.ItemCategory;
import com.bidvault.domain.item.Vehicle;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.dto.Auction;
import com.bidvault.service.AuctionService;
import com.bidvault.service.AuthService;

import java.io.*;
import java.net.Socket;
import java.util.List;

/**
 * Xử lý toàn bộ giao tiếp với một client cụ thể — trái tim của tầng networking.
 *
 * <p><b>Vai trò:</b> Mỗi client kết nối tạo ra 1 instance ClientHandler riêng,
 * chạy trên thread daemon độc lập. Handler này:
 * <ol>
 *   <li>Đọc Request từ client qua RPC socket (Port 9999)</li>
 *   <li>Dispatch đến handler method tương ứng theo RequestType</li>
 *   <li>Gửi Response trở lại client (đồng bộ)</li>
 *   <li>Đồng thời nhận sự kiện từ Auction domain và push Message về client (Port 10000)</li>
 * </ol>
 * </p>
 *
 * <p><b>Implements Runnable:</b> Để chạy trên Thread riêng.
 * run() là vòng lặp chính đọc Request liên tục.</p>
 *
 * <p><b>Implements AuctionObserver:</b> Để nhận sự kiện đấu giá (onBidPlaced,
 * onAuctionStatusChanged, onAuctionExtended) và tự động push Message về client.
 * Observer Pattern — AuctionService notifyObservers() → ClientHandler.onBidPlaced() →
 * sendPushMessage().</p>
 *
 * <p><b>Session state:</b> Mỗi ClientHandler lưu:
 * <ul>
 *   <li>{@code currentUser} — ai đang đăng nhập trên connection này</li>
 *   <li>{@code watchingAuctionId} — phiên nào đang xem (để lọc push events)</li>
 * </ul>
 * </p>
 *
 * @see AuctionServer  Server tạo và quản lý ClientHandler
 * @see AuctionObserver Observer interface nhận sự kiện đấu giá
 */
public class ClientHandler implements Runnable, AuctionObserver {

    // ═══════════════════════════════════════════════════════
    // RPC Socket — kênh đồng bộ Request/Response
    // ═══════════════════════════════════════════════════════

    /**
     * Socket kết nối RPC với client (Port 9999).
     * Dùng để đọc Request từ client và gửi Response về.
     */
    private final Socket rpcSocket;

    /**
     * Stream đọc object từ RPC socket.
     * Java ObjectInputStream cho phép deserialize object qua network.
     */
    private ObjectInputStream rpcIn;

    /**
     * Stream ghi object ra RPC socket.
     * Java ObjectOutputStream serialize object → byte stream → gửi qua TCP.
     */
    private ObjectOutputStream rpcOut;

    // ═══════════════════════════════════════════════════════
    // Push Socket — kênh Server → Client (server-initiated)
    // ═══════════════════════════════════════════════════════

    /**
     * Socket kết nối push với client (Port 10000).
     * Được gán sau bởi AuctionServer.acceptPushConnections() — không có ngay lúc tạo handler.
     * Null cho đến khi server ghép xong push socket.
     */
    private Socket pushSocket;

    /**
     * Stream ghi object ra push socket.
     * Dùng để push Message realtime xuống client (BID_UPDATE, AUCTION_STATUS_CHANGE...).
     */
    private ObjectOutputStream pushOut;

    /**
     * Tham chiếu đến AuctionServer.
     * Dùng để: (1) broadcast Message, (2) removeClient() khi client ngắt kết nối.
     */
    private final AuctionServer server;

    /**
     * Địa chỉ IP của client (dạng "192.168.1.x").
     * Dùng để ghép RPC socket với push socket (cùng IP = cùng client).
     */
    private final String clientIp;

    // ═══════════════════════════════════════════════════════
    // Services — tầng nghiệp vụ
    // ═══════════════════════════════════════════════════════

    /**
     * Service xử lý nghiệp vụ đấu giá: đặt giá, tạo phiên, auto-bid, lấy danh sách...
     * Singleton — dùng chung 1 instance để chia sẻ auctionCache.
     */
    private final AuctionService auctionService = AuctionService.getInstance();

    /**
     * Service xử lý xác thực: đăng nhập (login), đăng ký (register).
     * Singleton.
     */
    private final AuthService authService = AuthService.getInstance();

    /**
     * Repository CRUD sản phẩm — đọc/ghi bảng items trong DB.
     * Không dùng Singleton vì ItemRepository nhẹ, không cần chia sẻ state.
     */
    private final ItemRepository itemRepo = new ItemRepository();

    /**
     * Repository CRUD người dùng — đọc/ghi bảng users trong DB.
     */
    private final UserRepository userRepo = new UserRepository();

    // ═══════════════════════════════════════════════════════
    // Session state — trạng thái của connection này
    // ═══════════════════════════════════════════════════════

    /**
     * Người dùng hiện đang đăng nhập trên connection này.
     * null khi chưa đăng nhập hoặc sau khi đăng xuất.
     * Được set khi handleLogin() thành công.
     */
    private User currentUser;

    /**
     * ID phiên đấu giá client đang xem (BiddingRoomController đang mở).
     * Dùng để lọc push events — chỉ push khi phiên này có sự kiện.
     * null nếu client chưa mở phòng đấu giá nào.
     * Được set khi handleGetAuctionDetails() được gọi.
     */
    private String watchingAuctionId;

    /**
     * Khởi tạo ClientHandler với RPC socket và tham chiếu đến server.
     * Push socket chưa có ở đây — được set sau bởi AuctionServer.
     *
     * @param rpcSocket Socket RPC vừa được AuctionServer.accept()
     * @param server    AuctionServer quản lý tất cả ClientHandler
     */
    public ClientHandler(Socket rpcSocket, AuctionServer server) {
        this.rpcSocket = rpcSocket;                                      // Lưu socket để dùng sau
        this.server    = server;                                         // Tham chiếu để broadcast/remove
        this.clientIp  = rpcSocket.getInetAddress().getHostAddress();   // Lấy IP client ngay lúc tạo
    }

    /**
     * @return Địa chỉ IP của client — dùng để ghép push socket trong AuctionServer.
     */
    public String getClientIp() { return clientIp; }

    /**
     * @return true nếu push socket đã được gán — client sẵn sàng nhận push Message.
     */
    public boolean hasPushSocket() { return pushSocket != null; }

    /**
     * Gán push socket và khởi tạo stream ghi.
     *
     * <p>{@code synchronized} vì AuctionServer.acceptPushConnections() chạy trên thread riêng
     * — có thể gọi setPushSocket() khi run() đang chạy trên thread khác.
     * Synchronized đảm bảo chỉ 1 thread set pushOut tại một thời điểm.</p>
     *
     * <p>Flush() ngay sau khi tạo ObjectOutputStream là bắt buộc:
     * Java gửi header bytes khi tạo stream — phải flush để client nhận header
     * trước khi tạo ObjectInputStream tương ứng (tránh deadlock).</p>
     *
     * @param pushSocket Push socket vừa kết nối từ client (Port 10000)
     */
    public synchronized void setPushSocket(Socket pushSocket) {
        this.pushSocket = pushSocket; // Lưu socket
        try {
            // Tạo ObjectOutputStream → gửi header bytes → flush ngay
            this.pushOut = new ObjectOutputStream(pushSocket.getOutputStream());
            this.pushOut.flush(); // QUAN TRỌNG: flush header để tránh deadlock với client
            System.out.println("[Handler] Push socket ready cho: " + clientIp);
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi init pushOut: " + e.getMessage());
        }
    }

    /**
     * Vòng lặp chính của ClientHandler — chạy trên thread daemon riêng.
     *
     * <p><b>Khởi tạo streams:</b>
     * ObjectOutputStream phải được tạo TRƯỚC ObjectInputStream.
     * Lý do: Java gửi header khi tạo OOS, và OIS đọc header khi khởi tạo.
     * Nếu cả 2 phía đều tạo OIS trước → deadlock (ai cũng chờ header của nhau).</p>
     *
     * <p><b>Vòng lặp đọc Request:</b>
     * Liên tục đọc object từ rpcIn. Mỗi object đọc được phải là Request.
     * Khi client ngắt: readObject() ném EOFException hoặc SocketException → thoát vòng lặp.</p>
     *
     * <p><b>Cleanup:</b> Luôn gọi cleanup() trong finally để đóng stream/socket
     * và xóa handler khỏi connectedClients — dù thành công hay lỗi.</p>
     */
    @Override
    public void run() {
        try {
            // Tạo OOS trước OIS (quan trọng — tránh deadlock)
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush(); // Flush header ngay

            rpcIn = new ObjectInputStream(rpcSocket.getInputStream());

            // Vòng lặp chính: đọc Request liên tục cho đến khi socket đóng
            while (!rpcSocket.isClosed()) {
                try {
                    Object obj = rpcIn.readObject(); // BLOCKING: đợi Request từ client
                    if (obj instanceof Request req) { // Pattern matching (Java 16+): chỉ xử lý Request
                        Response res = handleRequest(req); // Xử lý và lấy Response
                        sendRpcResponse(res);              // Gửi Response về client
                    }
                } catch (EOFException | java.net.SocketException e) {
                    // EOF: client đóng connection bình thường
                    // SocketException: mạng bị ngắt đột ngột
                    break; // Thoát vòng lặp → vào finally → cleanup
                } catch (ClassNotFoundException e) {
                    // Client gửi object không nhận ra (version mismatch)
                    sendRpcResponse(Response.error("Dữ liệu không hợp lệ"));
                }
            }
        } catch (IOException e) {
            System.err.println("[Handler] IO error: " + e.getMessage());
        } finally {
            cleanup(); // Luôn dọn dẹp khi kết thúc (dù thành công hay lỗi)
        }
    }

    /**
     * Điều phối Request đến handler method tương ứng theo RequestType.
     *
     * <p><b>Switch expression (Java 14+):</b> Mỗi RequestType → 1 handler method.
     * Không cần break; expression tự trả về giá trị từ case được match.
     * Default trả về error 400 cho RequestType không hỗ trợ.</p>
     *
     * <p><b>14 loại Request được hỗ trợ:</b>
     * <ul>
     *   <li>AUTH: LOGIN, REGISTER, LOGOUT</li>
     *   <li>AUCTION: GET_AUCTIONS, GET_AUCTION_DETAILS, CREATE_AUCTION</li>
     *   <li>BIDDING: PLACE_BID, SET_AUTO_BID</li>
     *   <li>ITEM: CREATE_ITEM, UPDATE_ITEM, DELETE_ITEM, GET_ITEMS</li>
     *   <li>USER: GET_PROFILE, UPDATE_PROFILE</li>
     * </ul>
     * </p>
     *
     * @param req Request nhận từ client
     * @return Response kết quả sau khi xử lý
     */
    private Response handleRequest(Request req) {
        // Log loại request và người gửi (anonymous nếu chưa đăng nhập)
        System.out.println("[Handler] " + req.getType()
                + " từ " + (currentUser != null ? currentUser.getUsername() : "anonymous"));

        // Dispatch đến handler tương ứng
        return switch (req.getType()) {
            case LOGIN               -> handleLogin(req);               // Đăng nhập
            case REGISTER            -> handleRegister(req);            // Đăng ký tài khoản
            case LOGOUT              -> handleLogout();                  // Đăng xuất
            case GET_AUCTIONS        -> handleGetAuctions();            // Lấy danh sách phiên
            case GET_AUCTION_DETAILS -> handleGetAuctionDetails(req);  // Chi tiết 1 phiên
            case PLACE_BID           -> handlePlaceBid(req);           // Đặt giá
            case CREATE_ITEM         -> handleCreateItem(req);          // Tạo sản phẩm
            case UPDATE_ITEM         -> handleUpdateItem(req);          // Cập nhật sản phẩm
            case DELETE_ITEM         -> handleDeleteItem(req);          // Xóa sản phẩm
            case GET_ITEMS           -> handleGetItems();               // Lấy sản phẩm của seller
            case CREATE_AUCTION      -> handleCreateAuction(req);       // Tạo phiên đấu giá
            case GET_PROFILE         -> handleGetProfile();             // Xem thông tin cá nhân
            case UPDATE_PROFILE      -> handleUpdateProfile(req);       // Cập nhật hồ sơ
            case SET_AUTO_BID        -> handleSetAutoBid(req);          // Cài đặt auto-bid
            default                  -> Response.error("Request không hỗ trợ", 400); // Không nhận dạng được
        };
    }

    /**
     * Xử lý LOGIN: xác thực tài khoản và lưu currentUser cho session này.
     *
     * <p>Sau khi thành công, mọi Request tiếp theo sẽ có currentUser != null,
     * các handler có thể dùng currentUser.getId() làm bidderId/sellerId.</p>
     *
     * @param req Params: username, password, role (String của UserRole enum)
     * @return Response thành công kèm User object (Bidder/Seller/Admin), hoặc 401
     */
    private Response handleLogin(Request req) {
        try {
            String username = (String) req.getParam("username");              // Tên đăng nhập
            String password = (String) req.getParam("password");              // Mật khẩu plain text
            UserRole role   = UserRole.valueOf((String) req.getParam("role")); // Chuyển String → enum

            // AuthService.login() hash password và so sánh với DB → trả về User hoặc throw
            currentUser = authService.login(username, password, role);

            return Response.ok("Đăng nhập thành công", currentUser); // Trả lại User object cho client
        } catch (Exception e) {
            return Response.error(e.getMessage(), 401); // 401 Unauthorized
        }
    }

    /**
     * Xử lý REGISTER: tạo tài khoản mới (Bidder hoặc Seller).
     * Admin không được đăng ký qua form — chỉ seed trong DB.
     *
     * @param req Params: firstName, lastName, email, username, password, role
     * @return Response thành công, hoặc lỗi nếu username đã tồn tại
     */
    private Response handleRegister(Request req) {
        try {
            authService.register(
                    (String) req.getParam("firstName"),              // Họ
                    (String) req.getParam("lastName"),               // Tên
                    (String) req.getParam("email"),                  // Email
                    (String) req.getParam("username"),               // Username
                    (String) req.getParam("password"),               // Mật khẩu (sẽ được hash)
                    UserRole.valueOf((String) req.getParam("role")), // BIDDER hoặc SELLER
                    "", "");                                          // phone, city — chưa dùng
            return Response.ok("Đăng ký thành công");
        } catch (Exception e) {
            return Response.error(e.getMessage()); // Ví dụ: "Tên đăng nhập đã tồn tại"
        }
    }

    /**
     * Xử lý LOGOUT: xóa trạng thái session (currentUser, watchingAuctionId).
     * Connection vẫn còn — client chỉ về trang login, không đóng socket.
     *
     * @return Response xác nhận đăng xuất thành công
     */
    private Response handleLogout() {
        currentUser       = null; // Xóa session — request tiếp theo coi như anonymous
        watchingAuctionId = null; // Không còn theo dõi phiên nào
        return Response.ok("Đã đăng xuất");
    }

    /**
     * Xử lý GET_AUCTIONS: lấy danh sách tất cả phiên đấu giá (DTO).
     *
     * @return Response thành công kèm List&lt;dto.Auction&gt;, hoặc lỗi
     */
    private Response handleGetAuctions() {
        try {
            List<Auction> list = auctionService.getAllAuctions(); // Lấy từ DB qua AuctionService
            // Cast List thành Serializable để truyền vào Response (ObjectOutputStream cần Serializable)
            return Response.ok("OK", (java.io.Serializable) list);
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý GET_AUCTION_DETAILS: lấy chi tiết 1 phiên và đánh dấu client đang xem phiên này.
     *
     * <p>{@code watchingAuctionId = id} → Client sẽ nhận push Message của phiên này.
     * Khi AuctionObserver.onBidPlaced() được gọi, handler kiểm tra watchingAuctionId
     * để quyết định có push hay không.</p>
     *
     * @param req Params: auctionId (UUID của phiên)
     * @return Response thành công kèm dto.Auction, hoặc 404 nếu không tìm thấy
     */
    private Response handleGetAuctionDetails(Request req) {
        try {
            String id = (String) req.getParam("auctionId");
            watchingAuctionId = id; // Đánh dấu: client đang xem phiên này → nhận push events
            Auction a = auctionService.getAuctionById(id); // Lấy DTO từ service
            return a != null
                    ? Response.ok("OK", a)                    // Tìm thấy → trả về DTO
                    : Response.error("Không tìm thấy", 404); // 404 Not Found
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý PLACE_BID: đặt giá cho phiên đấu giá.
     *
     * <p><b>Luồng sau khi đặt giá thành công:</b>
     * <ol>
     *   <li>auctionService.placeBid() — ghi vào domain + DB</li>
     *   <li>Tra username của bidder (để hiển thị tên trong UI)</li>
     *   <li>Lấy Auction DTO mới nhất (với giá vừa cập nhật)</li>
     *   <li>broadcast() BID_UPDATE đến TẤT CẢ client (kể cả người đặt)</li>
     *   <li>Trả Response về cho người đặt</li>
     * </ol>
     * </p>
     *
     * @param req Params: auctionId, amount; userId trong session (currentUser)
     * @return Response thành công kèm Auction đã cập nhật, hoặc lỗi
     */
    private Response handlePlaceBid(Request req) {
        // Kiểm tra đã đăng nhập chưa — bidder phải có tài khoản
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId"); // Phiên muốn đặt giá
            // ((Number) ...).doubleValue(): an toàn khi client gửi Integer hoặc Double
            double amount    = ((Number) req.getParam("amount")).doubleValue(); // Số tiền đặt giá

            // Lấy bidderId: ưu tiên từ req.getUserId() (nếu có), fallback về currentUser.getId()
            String bidderId  = req.getUserId() != null ? req.getUserId() : currentUser.getId();

            // Gọi service đặt giá — trả false nếu giá không hợp lệ (thấp hơn hiện tại)
            boolean ok = auctionService.placeBid(auctionId, bidderId, amount);
            if (!ok) return Response.error("Giá phải cao hơn giá hiện tại.");

            // Tra username để broadcast kèm tên người thắng (UI hiển thị "Người A vừa đặt 500,000đ")
            User bidder = userRepo.findById(bidderId);
            String bidderName = (bidder != null && bidder.getUsername() != null)
                    ? bidder.getUsername() : bidderId; // Fallback về ID nếu không tìm thấy user

            // Lấy DTO auction mới nhất (đã có giá vừa đặt)
            Auction updated = auctionService.getAuctionById(auctionId);

            // Broadcast BID_UPDATE đến TẤT CẢ client — mọi người xem phiên này đều thấy giá mới
            server.broadcast(new Message(MessageType.BID_UPDATE, updated, bidderName));

            return Response.ok("Đặt giá thành công!", updated); // Trả về DTO cho người đặt
        } catch (Exception e) {
            return Response.error("Lỗi: " + e.getMessage());
        }
    }

    /**
     * Xử lý CREATE_ITEM: tạo sản phẩm mới cho seller.
     *
     * <p>Tạo đúng subclass (Electronics/Art/Vehicle) theo category,
     * gán sellerId = currentUser.getId(), lưu vào DB.</p>
     *
     * @param req Params: name, description, startPrice, category,
     *            brand (Electronics), artist (Art), make (Vehicle)
     * @return Response thành công kèm Item đã lưu, hoặc lỗi
     */
    private Response handleCreateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String name       = (String) req.getParam("name");         // Tên sản phẩm
            String desc       = (String) req.getParam("description");  // Mô tả chung
            double startPrice = ((Number) req.getParam("startPrice")).doubleValue(); // Giá khởi điểm
            ItemCategory cat  = ItemCategory.valueOf((String) req.getParam("category")); // Loại

            // Tạo đúng subclass theo category (OOP Polymorphism)
            Item item = switch (cat) {
                case ELECTRONICS -> new Electronics(null, name, startPrice);
                case ART         -> new Art(null, name, startPrice);
                case VEHICLE     -> new Vehicle(null, name, startPrice);
                default          -> new Electronics(null, name, startPrice);
            };
            item.setDescription(desc != null ? desc : ""); // Gán mô tả (không null)
            item.setSellerId(currentUser.getId());          // Gán chủ sở hữu = người đang đăng nhập

            Item saved = itemRepo.save(item); // INSERT vào DB
            return saved != null
                    ? Response.ok("Tạo sản phẩm thành công", saved) // Trả về Item đã lưu
                    : Response.error("Lưu thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý UPDATE_ITEM: cập nhật thông tin sản phẩm (tên, giá, mô tả, category).
     * Client gửi toàn bộ Item object đã sửa trong params.
     *
     * @param req Params: item (Item object đã sửa — Serializable)
     * @return Response thành công hoặc lỗi
     */
    private Response handleUpdateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            Item item = (Item) req.getParam("item"); // Deserialize Item object từ params
            return itemRepo.update(item)
                    ? Response.ok("Cập nhật thành công")
                    : Response.error("Cập nhật thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý DELETE_ITEM: xóa sản phẩm khỏi DB theo itemId.
     *
     * @param req Params: itemId (UUID của sản phẩm cần xóa)
     * @return Response thành công hoặc lỗi
     */
    private Response handleDeleteItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String id = (String) req.getParam("itemId"); // UUID sản phẩm
            return itemRepo.delete(id)
                    ? Response.ok("Xóa thành công")
                    : Response.error("Xóa thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý GET_ITEMS: lấy danh sách sản phẩm của seller đang đăng nhập.
     * Chỉ trả sản phẩm thuộc currentUser (lọc theo sellerId).
     *
     * @return Response thành công kèm List&lt;Item&gt;, hoặc lỗi
     */
    private Response handleGetItems() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            // findBySeller: chỉ lấy item có seller_id = currentUser.getId()
            return Response.ok("OK",
                    (java.io.Serializable) itemRepo.findBySeller(currentUser.getId()));
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý CREATE_AUCTION: tạo phiên đấu giá mới cho 1 sản phẩm.
     *
     * @param req Params: itemId, durationHours (thời gian phiên tính bằng giờ)
     * @return Response thành công kèm dto.Auction vừa tạo, hoặc lỗi
     */
    private Response handleCreateAuction(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String itemId        = (String) req.getParam("itemId");                    // ID sản phẩm
            int    durationHours = ((Number) req.getParam("durationHours")).intValue(); // Thời gian (giờ)

            // AuctionService tự tạo Auction domain, lưu DB, wrap thành DTO
            Auction a = auctionService.createAuction(itemId, durationHours);
            return a != null
                    ? Response.ok("Tạo phiên thành công", a) // Trả DTO về client
                    : Response.error("Tạo phiên thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    /**
     * Xử lý GET_PROFILE: trả về thông tin người dùng hiện đang đăng nhập.
     *
     * @return Response thành công kèm User object (với tất cả thông tin), hoặc 401
     */
    private Response handleGetProfile() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        return Response.ok("OK", currentUser); // Trả lại User object (Bidder/Seller/Admin)
    }

    /**
     * Gửi Response qua RPC socket về client (đồng bộ, thread-safe).
     *
     * <p>{@code synchronized} vì nhiều thread có thể gọi sendRpcResponse()
     * (dù thực tế handler chỉ có 1 thread RPC, nhưng phòng ngừa).</p>
     *
     * <p>{@code reset()} sau mỗi lần ghi: xóa cache của ObjectOutputStream.
     * Không reset → OOS cache object cũ → client nhận object cũ thay vì mới.
     * Ví dụ: gửi Auction lần 1 (giá 100k) → gửi Auction lần 2 (giá 200k)
     * Nếu không reset, OOS ghi "giống object trước" → client nhận giá 100k lần 2.</p>
     *
     * @param response Response cần gửi về client
     */
    public synchronized void sendRpcResponse(Response response) {
        try {
            rpcOut.writeObject(response); // Serialize Response → byte stream → TCP
            rpcOut.flush();               // Đẩy byte stream ra socket (không đợi buffer đầy)
            rpcOut.reset();               // Xóa object cache (quan trọng cho object gửi nhiều lần)
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi gửi RPC Response: " + e.getMessage());
        }
    }

    /**
     * Gửi Message push qua push socket về client (realtime, thread-safe).
     *
     * <p>{@code synchronized} vì nhiều thread có thể push đồng thời:
     * AuctionObserver callbacks + broadcast() từ thread khác.</p>
     *
     * <p>Bỏ qua nếu pushOut == null (push socket chưa được ghép vào handler).
     * Điều này xảy ra khi client mới kết nối RPC nhưng push socket chưa đến.</p>
     *
     * @param message Message cần push về client
     */
    public synchronized void sendPushMessage(Message message) {
        if (pushOut == null) return; // Push socket chưa sẵn sàng → bỏ qua
        try {
            pushOut.writeObject(message); // Serialize Message → byte stream → TCP push
            pushOut.flush();              // Đẩy buffer
            pushOut.reset();              // Xóa cache (tránh gửi object cũ)
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi push Message: " + e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════
    // AuctionObserver callbacks — nhận sự kiện từ domain
    // ═══════════════════════════════════════════════════════

    /**
     * Callback: được gọi khi có giá mới đặt trong phiên (Observer Pattern).
     *
     * <p>AuctionService.processAutoBidsFromDb() → Auction.notifyObservers() →
     * tất cả ClientHandler đăng ký → onBidPlaced().
     * Handler kiểm tra xem client có đang xem phiên này không → push nếu có.</p>
     *
     * @param event Sự kiện bid: auctionId, BidTransaction (bidderId, amount, timestamp)
     */
    @Override
    public void onBidPlaced(BidEvent event) {
        // Chỉ push nếu client đang xem đúng phiên này
        if (watchingAuctionId != null && watchingAuctionId.equals(event.getAuctionId())) {
            sendPushMessage(new Message(
                    MessageType.BID_UPDATE,                     // Loại: cập nhật giá
                    event,                                       // Payload: BidEvent (bidderId + amount)
                    event.getTransaction().getBidderId()         // senderId: ai đặt giá
            ));
        }
    }

    /**
     * Callback: được gọi khi trạng thái phiên thay đổi (RUNNING→FINISHED, OPEN→RUNNING...).
     *
     * <p>Client nhận Message → BiddingRoomController kiểm tra AUCTION_STATUS_CHANGE
     * → hiển thị "Phiên đã kết thúc" hoặc điều hướng sang trang kết quả.</p>
     *
     * @param auction   Phiên đấu giá vừa đổi trạng thái
     * @param newStatus Trạng thái mới (FINISHED, CANCELLED...)
     */
    @Override
    public void onAuctionStatusChanged(
            com.bidvault.domain.auction.Auction auction,
            com.bidvault.domain.auction.AuctionStatus newStatus) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId())) {
            // Payload: "auctionId:FINISHED" — client parse để biết phiên nào và trạng thái gì
            sendPushMessage(new Message(
                    MessageType.AUCTION_STATUS_CHANGE,
                    auction.getId() + ":" + newStatus.name(), // Ví dụ: "abc-123:FINISHED"
                    null
            ));
        }
    }

    /**
     * Callback: được gọi khi phiên được gia hạn thêm thời gian (anti-sniping).
     *
     * <p>Anti-sniping: bid trong 30 giây cuối → gia hạn thêm 60 giây.
     * Tất cả client xem phiên cần biết endTime mới để cập nhật đồng hồ đếm ngược.</p>
     *
     * @param auction      Phiên được gia hạn
     * @param extraSeconds Số giây gia hạn thêm (thường là 60)
     */
    @Override
    public void onAuctionExtended(
            com.bidvault.domain.auction.Auction auction, int extraSeconds) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId())) {
            // Payload: "EXTENDED:60" — client parse để biết đây là gia hạn và bao nhiêu giây
            sendPushMessage(new Message(
                    MessageType.SYSTEM_MESSAGE,
                    "EXTENDED:" + extraSeconds, // Ví dụ: "EXTENDED:60"
                    null
            ));
        }
    }

    /**
     * Xử lý UPDATE_PROFILE: cập nhật fullName, email và tuỳ chọn đổi mật khẩu.
     *
     * <p><b>Luồng xử lý:</b>
     * <ol>
     *   <li>Nếu có newPassword → kiểm tra oldPassword trước</li>
     *   <li>changePassword(): hash so sánh với DB → cập nhật hash mới</li>
     *   <li>updateProfile(): cập nhật fullName, email trong DB</li>
     *   <li>Đồng bộ lại currentUser trong memory (tránh stale data)</li>
     *   <li>Broadcast PROFILE_UPDATED để Admin biết ai vừa thay đổi thông tin</li>
     * </ol>
     * </p>
     *
     * @param req Params: fullName, email, oldPassword (tuỳ chọn), newPassword (tuỳ chọn)
     * @return Response thành công kèm User đã cập nhật, hoặc lỗi
     */
    private Response handleUpdateProfile(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            // Lấy tham số — dùng giá trị hiện tại làm default nếu không có trong request
            String fullName    = getStringParam(req, "fullName",    currentUser.getFullName());
            String email       = getStringParam(req, "email",       currentUser.getEmail());
            String oldPassword = getStringParam(req, "oldPassword", null); // null nếu không đổi mật khẩu
            String newPassword = getStringParam(req, "newPassword", null); // null nếu không đổi mật khẩu

            UserRepository userRepo = new UserRepository(); // Repository riêng để tránh conflict

            // Đổi mật khẩu (chỉ khi newPassword không rỗng)
            if (newPassword != null && !newPassword.isBlank()) {
                if (oldPassword == null || oldPassword.isBlank())
                    return Response.error("Vui lòng nhập mật khẩu hiện tại"); // Bắt buộc có oldPassword

                // changePassword: hash oldPassword, so sánh với DB, cập nhật hash mới
                boolean changed = userRepo.changePassword(currentUser.getId(), oldPassword, newPassword);
                if (!changed) return Response.error("Mật khẩu hiện tại không đúng"); // oldPassword sai
            }

            // Cập nhật fullName và email trong DB
            boolean updated = userRepo.updateProfile(currentUser.getId(), fullName, email);
            if (!updated) return Response.error("Cập nhật thất bại");

            // Đồng bộ lại object currentUser trong memory
            // (không reload từ DB để tiết kiệm — chỉ cập nhật 2 field vừa thay đổi)
            currentUser.setFullName(fullName);
            currentUser.setEmail(email);

            // Broadcast PROFILE_UPDATED để Admin nhìn thấy thay đổi trong UserManagement
            server.broadcast(new Message(
                    MessageType.PROFILE_UPDATED,
                    fullName != null ? fullName : currentUser.getUsername(), // Tên hiển thị
                    currentUser.getUsername()                                 // Ai vừa update
            ));

            return Response.ok("Cập nhật thành công", currentUser); // Trả User mới nhất về client
        } catch (Exception e) {
            return Response.error("Lỗi cập nhật: " + e.getMessage());
        }
    }

    /**
     * Xử lý SET_AUTO_BID: cài đặt (hoặc cập nhật) auto-bid cho phiên đấu giá.
     *
     * <p>AuctionService.saveAutoBid() gọi AutoBidRepository.save() (UPSERT),
     * sau đó khởi chạy thread auto-bid cho phiên này nếu chưa có.</p>
     *
     * @param req Params: auctionId, maxBid (giá tối đa), increment (bước tăng giá)
     * @return Response thành công, hoặc lỗi nếu không lưu được
     */
    private Response handleSetAutoBid(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId");                   // Phiên đấu giá
            double maxBid    = ((Number) req.getParam("maxBid")).doubleValue();      // Giá tối đa tự động đặt
            double increment = ((Number) req.getParam("increment")).doubleValue();   // Bước tăng mỗi lần

            // Lưu auto-bid vào DB (UPSERT) và khởi chạy auto-bid engine
            boolean ok = auctionService.saveAutoBid(
                    auctionId, currentUser.getId(), maxBid, increment);
            return ok
                    ? Response.ok("Auto-bid đã được kích hoạt!")
                    : Response.error("Không thể lưu auto-bid");
        } catch (Exception e) {
            return Response.error("Lỗi auto-bid: " + e.getMessage());
        }
    }

    /**
     * Lấy tham số String từ Request với giá trị mặc định.
     *
     * <p>Pattern matching (Java 16+): {@code val instanceof String s}
     * vừa kiểm tra kiểu vừa cast — gọn hơn {@code (String) val}.</p>
     *
     * <p>Kiểm tra thêm {@code !s.isBlank()} để tránh nhận chuỗi rỗng
     * khi client gửi trường trống (ví dụ: "  " → dùng defaultValue).</p>
     *
     * @param req          Request chứa tham số
     * @param key          Tên tham số cần lấy
     * @param defaultValue Giá trị trả về nếu tham số null, không phải String, hoặc blank
     * @return Giá trị tham số hợp lệ, hoặc defaultValue
     */
    private String getStringParam(Request req, String key, String defaultValue) {
        Object val = req.getParam(key);                              // Lấy giá trị từ params map
        if (val instanceof String s && !s.isBlank()) return s;       // Hợp lệ → trả về
        return defaultValue;                                          // Không hợp lệ → dùng default
    }

    /**
     * Dọn dẹp toàn bộ tài nguyên khi client ngắt kết nối.
     *
     * <p>Đóng streams trước khi đóng socket (đúng thứ tự — tránh resource leak).
     * Dùng try-catch riêng cho từng close() để 1 lỗi không block các close khác.</p>
     *
     * <p>Gọi server.removeClient(this) để xóa khỏi connectedClients —
     * client ngắt kết nối sẽ không nhận broadcast nữa.</p>
     */
    private void cleanup() {
        try { if (rpcIn      != null) rpcIn.close();         } catch (IOException ignored) {} // Đóng stream đọc RPC
        try { if (rpcOut     != null) rpcOut.close();        } catch (IOException ignored) {} // Đóng stream ghi RPC
        try { if (!rpcSocket.isClosed()) rpcSocket.close();  } catch (IOException ignored) {} // Đóng RPC socket
        try { if (pushOut    != null) pushOut.close();       } catch (IOException ignored) {} // Đóng stream ghi push
        try { if (pushSocket != null) pushSocket.close();    } catch (IOException ignored) {} // Đóng push socket

        server.removeClient(this); // Xóa handler khỏi danh sách — không broadcast nữa
        System.out.println("[Handler] Cleanup: "
                + (currentUser != null ? currentUser.getUsername() : clientIp));
    }
}
