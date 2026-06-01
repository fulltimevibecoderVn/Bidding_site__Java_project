package com.bidvault.networking;

import com.bidvault.service.AuctionScheduler;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class AuctionServer {

    // RPC xử lý request/response; push gửi cập nhật realtime cho client.
    public static final int PORT      = 9999;

    public static final int PUSH_PORT = PORT + 1;

    private final Set<ClientHandler> connectedClients =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static void main(String[] args) {

        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║        BidVault Auction Server       ║");
        System.out.println("╚══════════════════════════════════════╝");

        AuctionScheduler.getInstance().start();
        System.out.println("[Server] AuctionScheduler đã khởi động.");

        new AuctionServer().start();
    }

    public void start() {

        // Push chạy riêng để không chặn luồng RPC.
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

    private void acceptPushConnections() {
        try (ServerSocket pushServer = new ServerSocket(PUSH_PORT)) {
            System.out.println("[Server] Push server sẵn sàng trên cổng " + PUSH_PORT);

            while (true) {

                Socket pushSocket = pushServer.accept();
                String ip = pushSocket.getInetAddress().getHostAddress();
                System.out.println("[Server] Push kết nối từ: " + ip);

                boolean matched = false;
                for (ClientHandler h : connectedClients) {

                    // Ghép hai socket của cùng client theo IP.
                    if (!h.hasPushSocket() && h.getClientIp().equals(ip)) {
                        h.setPushSocket(pushSocket);
                        matched = true;
                        System.out.println("[Server] Ghép push socket cho: " + ip);
                        break;
                    }
                }

                if (!matched) {
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException ignored) {}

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

    public void removeClient(ClientHandler handler) {
        connectedClients.remove(handler);
        System.out.println("[Server] Client rời đi. Còn: " + connectedClients.size());
    }

    public void broadcast(Message message) {
        System.out.println("[Server] Broadcast " + message.getType()
                + " → " + connectedClients.size() + " clients");

        for (ClientHandler c : connectedClients) c.sendPushMessage(message);
    }

    public void broadcastExcept(Message message, ClientHandler exclude) {
        for (ClientHandler c : connectedClients) {
            if (c != exclude) c.sendPushMessage(message);
        }
    }
}
