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

public class ClientHandler implements Runnable, AuctionObserver {

    // RPC nhận lệnh; push gửi cập nhật bất đồng bộ.
    private final Socket rpcSocket;

    private ObjectInputStream rpcIn;

    private ObjectOutputStream rpcOut;

    private Socket pushSocket;

    private ObjectOutputStream pushOut;

    private final AuctionServer server;

    private final String clientIp;

    private final AuctionService auctionService = AuctionService.getInstance();

    private final AuthService authService = AuthService.getInstance();

    private final ItemRepository itemRepo = new ItemRepository();

    private final UserRepository userRepo = new UserRepository();

    private User currentUser;

    private String watchingAuctionId;

    public ClientHandler(Socket rpcSocket, AuctionServer server) {
        this.rpcSocket = rpcSocket;
        this.server    = server;
        this.clientIp  = rpcSocket.getInetAddress().getHostAddress();
    }

    public String getClientIp() { return clientIp; }

    public boolean hasPushSocket() { return pushSocket != null; }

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

    @Override
    public void run() {
        try {
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush();

            rpcIn = new ObjectInputStream(rpcSocket.getInputStream());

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

    private Response handleRequest(Request req) {

        System.out.println("[Handler] " + req.getType()
                + " từ " + (currentUser != null ? currentUser.getUsername() : "anonymous"));

        // Gom routing request tại một chỗ để dễ kiểm soát.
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

    private Response handleLogin(Request req) {
        try {
            String username = (String) req.getParam("username");
            String password = (String) req.getParam("password");
            UserRole role   = UserRole.valueOf((String) req.getParam("role"));

            currentUser = authService.login(username, password, role);

            return Response.ok("Đăng nhập thành công", currentUser);
        } catch (Exception e) {
            return Response.error(e.getMessage(), 401);
        }
    }

    private Response handleRegister(Request req) {
        try {
            authService.register(
                    (String) req.getParam("firstName"),
                    (String) req.getParam("lastName"),
                    (String) req.getParam("email"),
                    (String) req.getParam("username"),
                    (String) req.getParam("password"),
                    UserRole.valueOf((String) req.getParam("role")),
                    "", "");
            return Response.ok("Đăng ký thành công");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleLogout() {
        currentUser       = null;
        watchingAuctionId = null;
        return Response.ok("Đã đăng xuất");
    }

    private Response handleGetAuctions() {
        try {
            List<Auction> list = auctionService.getAllAuctions();

            return Response.ok("OK", (java.io.Serializable) list);
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleGetAuctionDetails(Request req) {
        try {
            String id = (String) req.getParam("auctionId");
            watchingAuctionId = id;
            Auction a = auctionService.getAuctionById(id);
            return a != null
                    ? Response.ok("OK", a)
                    : Response.error("Không tìm thấy", 404);
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handlePlaceBid(Request req) {

        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String auctionId = (String) req.getParam("auctionId");

            double amount    = ((Number) req.getParam("amount")).doubleValue();

            String bidderId  = req.getUserId() != null ? req.getUserId() : currentUser.getId();

            boolean ok = auctionService.placeBid(auctionId, bidderId, amount);
            if (!ok) return Response.error("Giá phải cao hơn giá hiện tại.");

            User bidder = userRepo.findById(bidderId);
            String bidderName = (bidder != null && bidder.getUsername() != null)
                    ? bidder.getUsername() : bidderId;

            Auction updated = auctionService.getAuctionById(auctionId);

            // Báo cho các client để màn hình đấu giá cập nhật realtime.
            server.broadcast(new Message(MessageType.BID_UPDATE, updated, bidderName));

            return Response.ok("Đặt giá thành công!", updated);
        } catch (Exception e) {
            return Response.error("Lỗi: " + e.getMessage());
        }
    }

    private Response handleCreateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String name       = (String) req.getParam("name");
            String desc       = (String) req.getParam("description");
            double startPrice = ((Number) req.getParam("startPrice")).doubleValue();
            ItemCategory cat  = ItemCategory.valueOf((String) req.getParam("category"));

            Item item = switch (cat) {
                case ELECTRONICS -> new Electronics(null, name, startPrice);
                case ART         -> new Art(null, name, startPrice);
                case VEHICLE     -> new Vehicle(null, name, startPrice);
                default          -> new Electronics(null, name, startPrice);
            };
            item.setDescription(desc != null ? desc : "");
            item.setSellerId(currentUser.getId());

            Item saved = itemRepo.save(item);
            return saved != null
                    ? Response.ok("Tạo sản phẩm thành công", saved)
                    : Response.error("Lưu thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleUpdateItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            Item item = (Item) req.getParam("item");
            return itemRepo.update(item)
                    ? Response.ok("Cập nhật thành công")
                    : Response.error("Cập nhật thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleDeleteItem(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String id = (String) req.getParam("itemId");
            return itemRepo.delete(id)
                    ? Response.ok("Xóa thành công")
                    : Response.error("Xóa thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleGetItems() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {

            return Response.ok("OK",
                    (java.io.Serializable) itemRepo.findBySeller(currentUser.getId()));
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleCreateAuction(Request req) {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        try {
            String itemId        = (String) req.getParam("itemId");
            int    durationHours = ((Number) req.getParam("durationHours")).intValue();

            Auction a = auctionService.createAuction(itemId, durationHours);
            return a != null
                    ? Response.ok("Tạo phiên thành công", a)
                    : Response.error("Tạo phiên thất bại");
        } catch (Exception e) {
            return Response.error(e.getMessage());
        }
    }

    private Response handleGetProfile() {
        if (currentUser == null) return Response.error("Chưa đăng nhập", 401);
        return Response.ok("OK", currentUser);
    }

    public synchronized void sendRpcResponse(Response response) {
        try {
            rpcOut.writeObject(response);
            rpcOut.flush();
            // Tránh ObjectOutputStream gửi lại object cũ từ cache.
            rpcOut.reset();
        } catch (IOException e) {
            System.err.println("[Handler] Lỗi gửi RPC Response: " + e.getMessage());
        }
    }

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

    @Override
    public void onBidPlaced(BidEvent event) {

        if (watchingAuctionId != null && watchingAuctionId.equals(event.getAuctionId())) {
            sendPushMessage(new Message(
                    MessageType.BID_UPDATE,
                    event,
                    event.getTransaction().getBidderId()
            ));
        }
    }

    @Override
    public void onAuctionStatusChanged(
            com.bidvault.domain.auction.Auction auction,
            com.bidvault.domain.auction.AuctionStatus newStatus) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId())) {

            sendPushMessage(new Message(
                    MessageType.AUCTION_STATUS_CHANGE,
                    auction.getId() + ":" + newStatus.name(),
                    null
            ));
        }
    }

    @Override
    public void onAuctionExtended(
            com.bidvault.domain.auction.Auction auction, int extraSeconds) {
        if (watchingAuctionId != null && watchingAuctionId.equals(auction.getId())) {

            sendPushMessage(new Message(
                    MessageType.SYSTEM_MESSAGE,
                    "EXTENDED:" + extraSeconds,
                    null
            ));
        }
    }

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

            currentUser.setFullName(fullName);
            currentUser.setEmail(email);

            server.broadcast(new Message(
                    MessageType.PROFILE_UPDATED,
                    fullName != null ? fullName : currentUser.getUsername(),
                    currentUser.getUsername()
            ));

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
            return ok
                    ? Response.ok("Auto-bid đã được kích hoạt!")
                    : Response.error("Không thể lưu auto-bid");
        } catch (Exception e) {
            return Response.error("Lỗi auto-bid: " + e.getMessage());
        }
    }

    private String getStringParam(Request req, String key, String defaultValue) {
        Object val = req.getParam(key);
        if (val instanceof String s && !s.isBlank()) return s;
        return defaultValue;
    }

    private void cleanup() {
        try { if (rpcIn      != null) rpcIn.close();         } catch (IOException ignored) {}
        try { if (rpcOut     != null) rpcOut.close();        } catch (IOException ignored) {}
        try { if (!rpcSocket.isClosed()) rpcSocket.close();  } catch (IOException ignored) {}
        try { if (pushOut    != null) pushOut.close();       } catch (IOException ignored) {}
        try { if (pushSocket != null) pushSocket.close();    } catch (IOException ignored) {}

        server.removeClient(this);
        System.out.println("[Handler] Cleanup: "
                + (currentUser != null ? currentUser.getUsername() : clientIp));
    }
}
