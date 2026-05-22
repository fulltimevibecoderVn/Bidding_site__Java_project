package com.bidvault.NETWORKING;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.model.Auction;
import com.bidvault.service.AuctionService;
import com.bidvault.service.AuthService;
import com.bidvault.DATA.UserRepository;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * ServerClient — kết nối đến AuctionServer qua 2 Socket riêng biệt:
 *
 *   Socket 1 (rpc):  Client → Server (Request) + Server → Client (Response)
 *                    Dùng cho các lệnh đồng bộ: login, placeBid, getAuctions...
 *
 *   Socket 2 (push): Server → Client (Message) chủ động push
 *                    Dùng cho realtime: BID_UPDATE, STATUS_CHANGE...
 *
 * Tách 2 socket tránh xung đột stream giữa sendRequest() và listener thread.
 * Nếu không kết nối được Server → fallback về LOCAL mode (gọi Service trực tiếp).
 */
public class ServerClient {

    // ── Singleton ────────────────────────────────────────────────
    private static volatile ServerClient instance; // volatile cho Double-Checked Locking
    public static ServerClient getInstance() {
        if (instance == null) {
            synchronized (ServerClient.class) {
                if (instance == null) instance = new ServerClient();
            }
        }
        return instance;
    }

    // ── Socket 1: RPC (Request ↔ Response) ──────────────────────
    private Socket           rpcSocket;
    private ObjectOutputStream rpcOut;
    private ObjectInputStream  rpcIn;

    // ── Socket 2: Push (Message từ Server) ──────────────────────
    private Socket           pushSocket;
    private ObjectInputStream  pushIn;

    private boolean connected = false;

    // ── Listener realtime ────────────────────────────────────────
    private final List<Consumer<Message>> messageListeners = new CopyOnWriteArrayList<>();

    // ── Local fallback ───────────────────────────────────────────
    private final AuctionService localAuctionService = AuctionService.getInstance();
    private final AuthService    localAuthService    = AuthService.getInstance();

    private ServerClient() {}

    // ── Kết nối ─────────────────────────────────────────────────

    public boolean connect(String host, int port) {
        try {
            // Socket 1: RPC
            rpcSocket = new Socket(host, port);
            rpcOut = new ObjectOutputStream(rpcSocket.getOutputStream());
            rpcOut.flush();
            rpcIn  = new ObjectInputStream(rpcSocket.getInputStream());

            // Socket 2: Push (cổng port+1)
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

    public boolean connect() { return connect("localhost", AuctionServer.PORT); }
    public boolean isConnected() {
        return connected && rpcSocket != null && !rpcSocket.isClosed();
    }

    // ── Push listener thread ─────────────────────────────────────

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

    // ── RPC: gửi Request, nhận Response (synchronized, chỉ 1 thread dùng) ──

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

    // ── API public ───────────────────────────────────────────────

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

    public boolean placeBid(String auctionId, String bidderId, double amount) {
        if (isConnected()) {
            Request req = new Request(RequestType.PLACE_BID);
            req.addParam("auctionId", auctionId);
            req.addParam("amount",    amount);
            req.setUserId(bidderId);
            Response res = sendRequest(req);
            return res != null && res.isSuccess();
        }
        return localAuctionService.placeBid(auctionId, bidderId, amount);
    }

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
     * @return Response với data là User đã cập nhật nếu thành công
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
        // LOCAL fallback — không thể dùng, cần userId từ caller
        return Response.error("Không thể kết nối server");
    }

    /**
     * Overload cho LOCAL mode — truyền userId trực tiếp.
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
        return new com.bidvault.DATA.AutoBidRepository()
                .save(auctionId, bidderId, maxBid, increment);
    }

    // ── Listener management ──────────────────────────────────────

    public void addMessageListener(Consumer<Message> listener) {
        messageListeners.add(listener);
    }

    public void removeMessageListener(Consumer<Message> listener) {
        messageListeners.remove(listener);
    }

    // ── Disconnect ───────────────────────────────────────────────

    public void disconnect() {
        connected = false;
        try { if (rpcIn    != null) rpcIn.close();    } catch (IOException ignored) {}
        try { if (rpcOut   != null) rpcOut.close();   } catch (IOException ignored) {}
        try { if (rpcSocket!= null) rpcSocket.close();} catch (IOException ignored) {}
        try { if (pushIn   != null) pushIn.close();   } catch (IOException ignored) {}
        try { if (pushSocket!=null) pushSocket.close();} catch (IOException ignored) {}
        System.out.println("[Client] Đã ngắt kết nối.");
    }
}