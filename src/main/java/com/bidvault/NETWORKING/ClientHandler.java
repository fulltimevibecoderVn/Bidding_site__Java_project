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
 * ClientHandler — xử lý 1 Client:
 *   - rpcSocket : đọc Request → xử lý → gửi Response (đồng bộ)
 *   - pushSocket: chỉ gửi Message push xuống Client (realtime)
 */
public class ClientHandler implements Runnable, AuctionObserver {

    // ── RPC socket ───────────────────────────────────────────────
    private final Socket         rpcSocket;
    private ObjectInputStream    rpcIn;
    private ObjectOutputStream   rpcOut;

    // ── Push socket (được set sau bởi AuctionServer) ─────────────
    private Socket               pushSocket;
    private ObjectOutputStream   pushOut;

    private final AuctionServer server;
    private final String        clientIp;

    // ── Services ─────────────────────────────────────────────────
    private final AuctionService auctionService = AuctionService.getInstance();
    private final AuthService    authService    = AuthService.getInstance();
    private final ItemRepository itemRepo       = new ItemRepository();
    private final UserRepository userRepo       = new UserRepository();

    private User   currentUser;
    private String watchingAuctionId;

    public ClientHandler(Socket rpcSocket, AuctionServer server) {
        this.rpcSocket = rpcSocket;
        this.server    = server;
        this.clientIp  = rpcSocket.getInetAddress().getHostAddress();
    }

    public String  getClientIp()    { return clientIp; }
    public boolean hasPushSocket()  { return pushSocket != null; }

    /** Được gọi bởi AuctionServer khi push socket kết nối. */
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

    // ── Runnable: vòng lặp đọc Request ──────────────────────────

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

    // ── Điều phối Request ────────────────────────────────────────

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

    // ── Handlers ─────────────────────────────────────────────────

    private Response handleLogin(Request req) {
        try {
            String username = (String) req.getParam("username");
            String password = (String) req.getParam("password");
            UserRole role   = UserRole.valueOf((String) req.getParam("role"));
            currentUser = authService.login(username, password, role);
            return Response.ok("Đăng nhập thành công", currentUser);
        } catch (Exception e) { return Response.error(e.getMessage(), 401); }
    }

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

    private Response handleLogout() {
        currentUser = null; watchingAuctionId = null;
        return Response.ok("Đã đăng xuất");
    }

    private Response handleGetAuctions() {
        try {
            List<Auction> list = auctionService.getAllAuctions();
            return Response.ok("OK", (java.io.Serializable) list);
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handleGetAuctionDetails(Request req) {
        try {
            String id = (String) req.getParam("auctionId");
            watchingAuctionId = id;
            Auction a = auctionService.getAuctionById(id);
            return a != null ? Response.ok("OK", a) : Response.error("Không tìm thấy", 404);
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handlePlaceBid(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId");
            double amount    = ((Number) req.getParam("amount")).doubleValue();
            String bidderId  = req.getUserId() != null ? req.getUserId() : currentUser.getId();

            boolean ok = auctionService.placeBid(auctionId, bidderId, amount);
            if (!ok) return Response.error("Giá phải cao hơn giá hiện tại.");

            // Tra username để Client hiển thị đúng tên
            com.bidvault.USER_HIERACHY.User bidder = userRepo.findById(bidderId);
            String bidderName = (bidder != null && bidder.getUsername() != null)
                    ? bidder.getUsername() : bidderId;

            Auction updated = auctionService.getAuctionById(auctionId);
            // Broadcast realtime — senderId = username (không phải UUID)
            server.broadcast(new Message(MessageType.BID_UPDATE, updated, bidderName));

            return Response.ok("Đặt giá thành công!", updated);
        } catch (Exception e) { return Response.error("Lỗi: " + e.getMessage()); }
    }

    private Response handleCreateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String name       = (String) req.getParam("name");
            String desc       = (String) req.getParam("description");
            double startPrice = ((Number) req.getParam("startPrice")).doubleValue();
            ItemCategory cat  = ItemCategory.valueOf((String) req.getParam("category"));

            // Lấy tham số đặc thù theo từng loại sản phẩm (BUG FIX: trước đây truyền nhầm desc vào slot brand/artist/make)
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

    private Response handleUpdateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            Item item = (Item) req.getParam("item");
            return itemRepo.update(item) ? Response.ok("Cập nhật thành công")
                    : Response.error("Cập nhật thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handleDeleteItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String id = (String) req.getParam("itemId");
            return itemRepo.delete(id) ? Response.ok("Xóa thành công")
                    : Response.error("Xóa thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handleGetItems() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            return Response.ok("OK", (java.io.Serializable) itemRepo.findBySeller(currentUser.getId()));
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handleCreateAuction(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String itemId       = (String) req.getParam("itemId");
            int    durationHours = ((Number) req.getParam("durationHours")).intValue();
            Auction a = auctionService.createAuction(itemId, durationHours);
            return a != null ? Response.ok("Tạo phiên thành công", a)
                    : Response.error("Tạo phiên thất bại");
        } catch (Exception e) { return Response.error(e.getMessage()); }
    }

    private Response handleGetProfile() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        return Response.ok("OK", currentUser);
    }

    // ── Gửi dữ liệu ─────────────────────────────────────────────

    /** Gửi Response qua RPC socket (đồng bộ). */
    public synchronized void sendRpcResponse(Response response) {
        try {
            rpcOut.writeObject(response);
            rpcOut.flush();
            rpcOut.reset();
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi gửi RPC Response: " + e.getMessage());
        }
    }

    /** Gửi Message push qua push socket (realtime). */
    public synchronized void sendPushMessage(Message message) {
        if (pushOut == null) return; // push socket chưa sẵn sàng
        try {
            pushOut.writeObject(message);
            pushOut.flush();
            pushOut.reset();
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi push Message: " + e.getMessage());
        }
    }

    // ── AuctionObserver ──────────────────────────────────────────

    @Override
    public void onBidPlaced(BidEvent event) {
        if (watchingAuctionId != null && watchingAuctionId.equals(event.getAuctionId()))
            sendPushMessage(new Message(MessageType.BID_UPDATE, event,
                    event.getTransaction().getBidderId()));
    }

    @Override
    public void onAuctionStatusChanged(
            com.bidvault.AUCTION_CORE.Auction auction,
            com.bidvault.AUCTION_CORE.AuctionStatus newStatus) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId()))
            sendPushMessage(new Message(MessageType.AUCTION_STATUS_CHANGE,
                    auction.getId() + ":" + newStatus.name(), null));
    }

    @Override
    public void onAuctionExtended(
            com.bidvault.AUCTION_CORE.Auction auction, int extraSeconds) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId()))
            sendPushMessage(new Message(MessageType.SYSTEM_MESSAGE,
                    "EXTENDED:" + extraSeconds, null));
    }

    // ── Set Auto-Bid ─────────────────────────────────────────────

    private Response handleUpdateProfile(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String fullName    = getStringParam(req, "fullName",    currentUser.getFullName());
            String email       = getStringParam(req, "email",       currentUser.getEmail());
            String oldPassword = getStringParam(req, "oldPassword", null);
            String newPassword = getStringParam(req, "newPassword", null);

            UserRepository userRepo = new UserRepository();

            // Đổi mật khẩu nếu người dùng điền mật khẩu mới
            if (newPassword != null && !newPassword.isBlank()) {
                if (oldPassword == null || oldPassword.isBlank())
                    return Response.error("Vui lòng nhập mật khẩu hiện tại");
                boolean changed = userRepo.changePassword(currentUser.getId(), oldPassword, newPassword);
                if (!changed) return Response.error("Mật khẩu hiện tại không đúng");
            }

            // Cập nhật fullName và email
            boolean updated = userRepo.updateProfile(currentUser.getId(), fullName, email);
            if (!updated) return Response.error("Cập nhật thất bại");

            // Đồng bộ object trong memory
            currentUser.setFullName(fullName);
            currentUser.setEmail(email);

            return Response.ok("Cập nhật thành công", currentUser);
        } catch (Exception e) {
            return Response.error("Lỗi cập nhật: " + e.getMessage());
        }
    }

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


    // ── Helpers ──────────────────────────────────────────────────

    /** Lấy String param từ Request, trả về defaultValue nếu null/blank. */
    private String getStringParam(Request req, String key, String defaultValue) {
        Object val = req.getParam(key);
        if (val instanceof String s && !s.isBlank()) return s;
        return defaultValue;
    }

    // ── Cleanup ──────────────────────────────────────────────────

    private void cleanup() {
        try { if (rpcIn    != null) rpcIn.close();     } catch (IOException ignored) {}
        try { if (rpcOut   != null) rpcOut.close();    } catch (IOException ignored) {}
        try { if (!rpcSocket.isClosed()) rpcSocket.close(); } catch (IOException ignored) {}
        try { if (pushOut  != null) pushOut.close();   } catch (IOException ignored) {}
        try { if (pushSocket != null) pushSocket.close(); } catch (IOException ignored) {}
        server.removeClient(this);
        System.out.println("[Handler] Cleanup: " + (currentUser != null ? currentUser.getUsername() : clientIp));
    }
}