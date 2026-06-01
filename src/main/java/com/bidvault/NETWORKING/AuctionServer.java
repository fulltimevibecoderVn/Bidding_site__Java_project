package com.bidvault.networking;

import com.bidvault.service.AuctionScheduler;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Máy chủ đấu giá — điểm khởi đầu của toàn bộ ứng dụng phía Server.
 *
 * <p><b>Kiến trúc dual-port (2 cổng riêng biệt):</b>
 * <ul>
 *   <li><b>PORT 9999 — RPC (Remote Procedure Call):</b> Client gửi Request,
 *       Server xử lý và trả về Response đồng bộ (1 request → 1 response).</li>
 *   <li><b>PUSH_PORT 10000 — Server Push:</b> Server chủ động gửi Message
 *       xuống Client khi có sự kiện (bid mới, phiên kết thúc...) — không cần Client hỏi.</li>
 * </ul>
 * </p>
 *
 * <p><b>Tại sao cần 2 cổng?</b>
 * Nếu dùng 1 cổng cho cả RPC lẫn push, stream sẽ bị trộn lẫn:
 * Client đang đọc Response thì Server đẩy Message vào → Client nhầm loại object.
 * Tách 2 cổng → 2 luồng I/O độc lập → không conflict.</p>
 *
 * <p><b>Mỗi Client kết nối 2 socket:</b>
 * <ol>
 *   <li>RPC socket → Port 9999 (để gửi Request và nhận Response)</li>
 *   <li>Push socket → Port 10000 (để nhận Message realtime từ Server)</li>
 * </ol>
 * AuctionServer ghép 2 socket này vào cùng 1 {@link ClientHandler} theo IP.</p>
 *
 * <p><b>Luồng khởi động:</b>
 * <pre>
 *   main() → AuctionScheduler.start() → AuctionServer.start()
 *     ↓
 *   Thread "push-acceptor" (daemon) lắng nghe Port 10000
 *   Main thread lắng nghe Port 9999 (vòng lặp vô hạn)
 *     ↓ (mỗi client kết nối)
 *   Tạo ClientHandler → chạy trên Thread daemon "client-rpc-{IP}"
 * </pre>
 * </p>
 *
 * @see ClientHandler  Handler xử lý từng client cụ thể
 * @see AuctionScheduler  Scheduler tự động đóng phiên hết giờ
 */
public class AuctionServer {

    /** Cổng RPC — nhận Request từ Client và trả Response (đồng bộ). */
    public static final int PORT      = 9999;

    /**
     * Cổng push — Server chủ động gửi Message realtime xuống Client.
     * = PORT + 1 = 10000 (cạnh cổng RPC để dễ nhớ và cấu hình).
     */
    public static final int PUSH_PORT = PORT + 1; // 10000

    /**
     * Tập hợp các ClientHandler đang kết nối (thread-safe).
     *
     * <p><b>Tại sao dùng ConcurrentHashMap làm backing?</b>
     * Set thông thường (HashSet) không thread-safe — 2 thread cùng add/remove
     * có thể gây ConcurrentModificationException hoặc mất dữ liệu.
     * ConcurrentHashMap được thiết kế cho multi-thread → thread-safe.</p>
     *
     * <p>{@code Collections.newSetFromMap()} tạo Set view từ Map —
     * mọi add/remove trên Set đều đi qua Map (thread-safe).</p>
     *
     * <p>Dùng trong broadcast() để gửi Message đến TẤT CẢ client.
     * Dùng trong acceptPushConnections() để tìm ClientHandler theo IP.</p>
     */
    private final Set<ClientHandler> connectedClients =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    /**
     * Điểm khởi động ứng dụng Server (hàm main).
     *
     * <p>Thứ tự khởi động quan trọng:
     * <ol>
     *   <li>In banner thông tin Server</li>
     *   <li>Khởi động AuctionScheduler — lên lịch đóng phiên hết giờ từ DB</li>
     *   <li>Khởi động AuctionServer — bắt đầu nhận kết nối từ Client</li>
     * </ol>
     * </p>
     *
     * @param args Tham số dòng lệnh — không dùng
     */
    public static void main(String[] args) {
        // In banner khởi động (giúp nhận biết server đã start trong console)
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║        BidVault Auction Server       ║");
        System.out.println("╚══════════════════════════════════════╝");

        // Khởi động scheduler — tự động đóng phiên hết giờ mỗi 30 giây
        AuctionScheduler.getInstance().start();
        System.out.println("[Server] AuctionScheduler đã khởi động.");

        // Bắt đầu lắng nghe kết nối (blocking — giữ main thread chạy)
        new AuctionServer().start();
    }

    /**
     * Khởi động server: mở 2 cổng lắng nghe và xử lý kết nối đến.
     *
     * <p><b>Thread push-acceptor:</b> Chạy song song với main thread để
     * chấp nhận kết nối push (Port 10000). Là daemon thread để JVM tự
     * tắt khi main thread kết thúc.</p>
     *
     * <p><b>Main thread (RPC acceptor):</b> Vòng lặp vô hạn chấp nhận
     * kết nối RPC (Port 9999), tạo ClientHandler cho mỗi client mới,
     * chạy handler trên thread daemon riêng.</p>
     */
    public void start() {
        // Tạo thread daemon lắng nghe push connections (Port 10000)
        // Daemon: JVM tự tắt khi main thread kết thúc — không cần shutdown thủ công
        Thread pushAcceptor = new Thread(this::acceptPushConnections, "push-acceptor");
        pushAcceptor.setDaemon(true); // Đánh dấu daemon để JVM auto-stop
        pushAcceptor.start();         // Bắt đầu lắng nghe Port 10000 song song

        // Main thread lắng nghe RPC connections (Port 9999)
        // try-with-resources: ServerSocket tự đóng khi thoát khối try (dù lỗi)
        try (ServerSocket rpcServer = new ServerSocket(PORT)) {
            System.out.println("[Server] RPC  port: " + PORT);       // 9999
            System.out.println("[Server] Push port: " + PUSH_PORT);  // 10000

            // Vòng lặp vô hạn: liên tục chấp nhận client mới
            while (true) {
                // accept() BLOCKING: đợi đến khi có client kết nối mới
                Socket rpcSocket = rpcServer.accept();
                String ip = rpcSocket.getInetAddress().getHostAddress(); // Lấy IP client
                System.out.println("[Server] RPC kết nối từ: " + ip);

                // Tạo ClientHandler quản lý client này
                ClientHandler handler = new ClientHandler(rpcSocket, this);
                connectedClients.add(handler); // Thêm vào danh sách để broadcast sau này

                // Chạy handler trên thread daemon riêng — không block main thread
                // Mỗi client có 1 thread xử lý độc lập
                Thread t = new Thread(handler, "client-rpc-" + ip); // Đặt tên thread để debug
                t.setDaemon(true); // Daemon: tự tắt khi server tắt
                t.start();
                System.out.println("[Server] Clients: " + connectedClients.size()); // Log tổng số client
            }
        } catch (IOException e) {
            // IOException xảy ra khi không thể mở cổng hoặc server gặp lỗi I/O
            System.err.println("[Server] Lỗi RPC server: " + e.getMessage());
        }
    }

    /**
     * Lắng nghe push connections (Port 10000) và ghép với ClientHandler tương ứng.
     *
     * <p><b>Vấn đề ghép (matching):</b> Client kết nối cả 2 port gần như đồng thời.
     * RPC socket (Port 9999) và push socket (Port 10000) đến từ cùng IP.
     * Server cần ghép 2 socket này vào 1 ClientHandler theo IP client.</p>
     *
     * <p><b>Race condition:</b> Push socket có thể đến TRƯỚC khi RPC socket
     * được tạo ClientHandler và thêm vào connectedClients.
     * Giải pháp: nếu không tìm thấy handler ngay → chờ 500ms → thử lại.</p>
     *
     * <p><b>Giả thiết:</b> Mỗi IP chỉ có 1 ClientHandler chưa có push socket.
     * Nếu 1 IP kết nối nhiều lần (nhiều client trên cùng máy) có thể có bug —
     * nhưng trong thực tế desktop app 1 IP = 1 client.</p>
     */
    private void acceptPushConnections() {
        try (ServerSocket pushServer = new ServerSocket(PUSH_PORT)) {
            System.out.println("[Server] Push server sẵn sàng trên cổng " + PUSH_PORT);

            // Vòng lặp vô hạn: liên tục chấp nhận push socket mới
            while (true) {
                // accept() BLOCKING: đợi client kết nối Port 10000
                Socket pushSocket = pushServer.accept();
                String ip = pushSocket.getInetAddress().getHostAddress(); // IP của client
                System.out.println("[Server] Push kết nối từ: " + ip);

                // Tìm ClientHandler cùng IP chưa có push socket để ghép
                boolean matched = false;
                for (ClientHandler h : connectedClients) {
                    // Điều kiện ghép: cùng IP VÀ chưa có push socket
                    if (!h.hasPushSocket() && h.getClientIp().equals(ip)) {
                        h.setPushSocket(pushSocket); // Gán push socket → ClientHandler sẵn sàng push
                        matched = true;
                        System.out.println("[Server] Ghép push socket cho: " + ip);
                        break; // Thoát vòng lặp — đã ghép xong
                    }
                }

                // Không tìm thấy handler → RPC socket chưa đến kịp → thử lại sau 500ms
                if (!matched) {
                    try {
                        Thread.sleep(500); // Chờ 500ms để RPC handler được tạo và thêm vào connectedClients
                    } catch (InterruptedException ignored) {}

                    // Thử ghép lại sau khi chờ
                    for (ClientHandler h : connectedClients) {
                        if (!h.hasPushSocket() && h.getClientIp().equals(ip)) {
                            h.setPushSocket(pushSocket); // Lần thử lại — nếu vẫn không ghép được thì push socket bị bỏ
                            System.out.println("[Server] Ghép push socket (retry) cho: " + ip);
                            break;
                        }
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("[Server] Lỗi Push server: " + e.getMessage());
        }
    }

    /**
     * Xóa ClientHandler khỏi danh sách client khi client ngắt kết nối.
     *
     * <p>Được gọi từ {@link ClientHandler#cleanup()} trong khối finally của run().
     * Đảm bảo client đã ngắt không nhận broadcast nữa và không chiếm bộ nhớ.</p>
     *
     * @param handler Handler của client vừa ngắt kết nối
     */
    public void removeClient(ClientHandler handler) {
        connectedClients.remove(handler); // Xóa khỏi Set — an toàn với ConcurrentHashMap
        System.out.println("[Server] Client rời đi. Còn: " + connectedClients.size());
    }

    /**
     * Broadcast Message đến TẤT CẢ client đang kết nối qua push socket.
     *
     * <p>Dùng cho sự kiện liên quan mọi người: bid mới (mọi người trong phòng cần biết),
     * profile update (admin cần biết), thông báo hệ thống...</p>
     *
     * <p>Mỗi ClientHandler.sendPushMessage() là synchronized — thread-safe.</p>
     *
     * @param message Message cần broadcast đến toàn bộ client
     */
    public void broadcast(Message message) {
        System.out.println("[Server] Broadcast " + message.getType()
                + " → " + connectedClients.size() + " clients");
        // Duyệt tất cả client, gửi push message (mỗi client tự lọc theo watchingAuctionId)
        for (ClientHandler c : connectedClients) c.sendPushMessage(message);
    }

    /**
     * Broadcast Message đến tất cả client, NGOẠI TRỪ 1 client được chỉ định.
     *
     * <p>Dùng khi không muốn gửi ngược lại cho người vừa thực hiện hành động.
     * Ví dụ: người A đặt giá → thông báo cho B, C, D nhưng không cần thông báo lại A
     * (A đã biết kết quả qua Response của request PLACE_BID).</p>
     *
     * @param message  Message cần gửi
     * @param exclude  ClientHandler không được nhận Message này
     */
    public void broadcastExcept(Message message, ClientHandler exclude) {
        for (ClientHandler c : connectedClients) {
            if (c != exclude) c.sendPushMessage(message); // Bỏ qua client cần exclude
        }
    }
}
