package com.bidvault.NETWORKING;

import com.bidvault.service.AuctionScheduler;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Máy chủ đấu giá lắng nghe đồng thời trên hai cổng riêng biệt.
 *
 * <ul>
 *   <li><b>PORT (9999)</b>: nhận {@link Request} từ client, xử lý và trả {@link Response} (RPC đồng bộ).</li>
 *   <li><b>PUSH_PORT (10000)</b>: chỉ push {@link Message} xuống client theo thời gian thực.</li>
 * </ul>
 *
 * <p>Mỗi client kết nối cả hai cổng. {@link ClientHandler} quản lý cặp socket (rpc + push) của từng client.
 * Thiết kế tách biệt hai kênh giúp tránh xung đột stream giữa RPC và push realtime.</p>
 *
 * <p>Luồng khởi động:</p>
 * <ol>
 *   <li>Khởi động {@link AuctionScheduler} để lên lịch phiên đấu giá từ DB.</li>
 *   <li>Thread daemon {@code push-acceptor} lắng nghe kết nối push socket.</li>
 *   <li>Main thread lắng nghe kết nối RPC socket, tạo {@link ClientHandler} cho mỗi client mới.</li>
 * </ol>
 *
 * @see ClientHandler
 * @see AuctionScheduler
 */
public class AuctionServer {

    /** Cổng RPC — nhận Request từ client và gửi Response đồng bộ. */
    public static final int PORT      = 9999;

    /** Cổng push — server chủ động gửi Message realtime xuống client. */
    public static final int PUSH_PORT = PORT + 1;

    /**
     * Tập hợp các {@link ClientHandler} đang kết nối, thread-safe.
     * Dùng {@link ConcurrentHashMap} làm backing map để hỗ trợ truy cập đồng thời.
     */
    private final Set<ClientHandler> connectedClients =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    /**
     * Điểm khởi động ứng dụng Server.
     *
     * <p>Khởi động {@link AuctionScheduler} rồi gọi {@link #start()} để bắt đầu chấp nhận kết nối.</p>
     *
     * @param args Tham số dòng lệnh (không dùng)
     */
    public static void main(String[] args) {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║        BidVault Auction Server       ║");
        System.out.println("╚══════════════════════════════════════╝");
        AuctionScheduler.getInstance().start();
        System.out.println("[Server] AuctionScheduler đã khởi động.");
        new AuctionServer().start();
    }

    /**
     * Khởi động server: mở hai cổng lắng nghe và xử lý kết nối đến.
     *
     * <p>Thread daemon {@code push-acceptor} chạy song song để chấp nhận push socket.
     * Main thread vòng lặp vô hạn chấp nhận RPC socket, tạo {@link ClientHandler}
     * và khởi chạy trong thread daemon riêng.</p>
     */
    public void start() {
        Thread pushAcceptor = new Thread(this::acceptPushConnections, "push-acceptor");
        pushAcceptor.setDaemon(true);
        pushAcceptor.start();

        try (ServerSocket rpcServer = new ServerSocket(PORT)) {
            System.out.println("[Server] RPC  port: " + PORT);
            System.out.println("[Server] Push port: " + PUSH_PORT);

            while (true) {
                Socket rpcSocket = rpcServer.accept();
                String ip = rpcSocket.getInetAddress().getHostAddress();
                System.out.println("[Server] RPC kết nối từ: " + ip);

                ClientHandler handler = new ClientHandler(rpcSocket, this);
                connectedClients.add(handler);

                Thread t = new Thread(handler, "client-rpc-" + ip);
                t.setDaemon(true);
                t.start();
                System.out.println("[Server] Clients: " + connectedClients.size());
            }
        } catch (IOException e) {
            System.err.println("[Server] Lỗi RPC server: " + e.getMessage());
        }
    }

    /**
     * Lắng nghe và ghép push socket vào {@link ClientHandler} tương ứng.
     *
     * <p>Khi push socket kết nối, server tìm {@link ClientHandler} cùng IP chưa có push socket
     * và gán vào. Nếu chưa khớp (RPC socket chưa đến), thử lại sau 500 ms.</p>
     */
    private void acceptPushConnections() {
        try (ServerSocket pushServer = new ServerSocket(PUSH_PORT)) {
            System.out.println("[Server] Push server sẵn sàng trên cổng " + PUSH_PORT);
            while (true) {
                Socket pushSocket = pushServer.accept();
                String ip = pushSocket.getInetAddress().getHostAddress();
                System.out.println("[Server] Push kết nối từ: " + ip);

                boolean matched = false;
                for (ClientHandler h : connectedClients) {
                    if (!h.hasPushSocket() && h.getClientIp().equals(ip)) {
                        h.setPushSocket(pushSocket);
                        matched = true;
                        System.out.println("[Server] Ghép push socket cho: " + ip);
                        break;
                    }
                }
                if (!matched) {
                    // RPC socket chưa đến kịp — chờ rồi thử ghép lại
                    try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                    for (ClientHandler h : connectedClients) {
                        if (!h.hasPushSocket() && h.getClientIp().equals(ip)) {
                            h.setPushSocket(pushSocket);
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
     * Xóa {@link ClientHandler} khỏi danh sách client đang kết nối khi client ngắt.
     *
     * @param handler Handler của client vừa ngắt kết nối
     */
    public void removeClient(ClientHandler handler) {
        connectedClients.remove(handler);
        System.out.println("[Server] Client rời đi. Còn: " + connectedClients.size());
    }

    /**
     * Broadcast {@link Message} đến tất cả client đang kết nối qua push socket.
     *
     * @param message Thông điệp cần gửi đến toàn bộ client
     */
    public void broadcast(Message message) {
        System.out.println("[Server] Broadcast " + message.getType()
                + " → " + connectedClients.size() + " clients");
        for (ClientHandler c : connectedClients) c.sendPushMessage(message);
    }

    /**
     * Broadcast {@link Message} đến tất cả client, ngoại trừ một client được chỉ định.
     *
     * @param message Thông điệp cần gửi
     * @param exclude {@link ClientHandler} sẽ không nhận message này
     */
    public void broadcastExcept(Message message, ClientHandler exclude) {
        for (ClientHandler c : connectedClients) {
            if (c != exclude) c.sendPushMessage(message);
        }
    }
}
