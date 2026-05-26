package com.bidvault;

import com.bidvault.NETWORKING.AuctionServer;
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.service.AuctionScheduler;
import com.bidvault.util.SeedData;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Lớp App — điểm khởi động của ứng dụng BidVault.
 *
 * <p>Kế thừa {@link Application} của JavaFX. Khi chạy, thực hiện theo thứ tự:</p>
 * <ol>
 *   <li>Seed dữ liệu mẫu vào database (nếu cần)</li>
 *   <li>Reset thời gian kết thúc các phiên đang chạy về 24 giờ tới</li>
 *   <li>Khởi động {@link AuctionServer} nhúng trong background thread</li>
 *   <li>Kết nối {@link ServerClient} (client) vào server vừa khởi động</li>
 *   <li>Hiển thị màn hình đăng nhập (Login.fxml)</li>
 * </ol>
 *
 * <p><b>Kiến trúc nhúng (embedded):</b> Server và Client chạy trong cùng một process
 * JVM, giúp demo không cần hai máy riêng biệt. Nhiều instance ứng dụng có thể
 * kết nối vào cùng server (instance đầu tiên bind port 9999, các instance sau dùng lại).</p>
 */
public class App extends Application {

    /**
     * Phương thức khởi động JavaFX — được gọi tự động sau {@code main()}.
     *
     * @param stage Stage chính của JavaFX (cửa sổ ứng dụng)
     * @throws Exception nếu không load được FXML hoặc lỗi khởi tạo
     */
    @Override
    public void start(Stage stage) throws Exception {
        SeedData.run();
        resetAuctionEndTimes();
        startEmbeddedServer();

        // Kết nối Client đến Server, thử tối đa 3 lần (Server cần thời gian bind port)
        String serverHost = System.getProperty("server.host", "localhost");
        boolean networkMode = false;
        for (int i = 0; i < 3; i++) {
            networkMode = ServerClient.getInstance().connect(serverHost, 9999);
            if (networkMode) break;
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        System.out.println("[App] Chế độ: " + (networkMode
                ? "NETWORK (" + serverHost + ":9999)" : "LOCAL"));

        stage.setOnCloseRequest(e -> ServerClient.getInstance().disconnect());

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
        Scene scene = new Scene(loader.load(), 900, 620);
        stage.setTitle("BidVault System");
        stage.setScene(scene);
        stage.setMinWidth(900);
        stage.setMinHeight(620);
        stage.show();
    }

    /**
     * Khởi động {@link AuctionServer} trong background thread (daemon).
     *
     * <p>Chỉ instance đầu tiên mới bind được port 9999. Các instance sau
     * sẽ bị "Address already in use" và tự động dùng Server đang chạy.</p>
     */
    private void startEmbeddedServer() {
        Thread serverThread = new Thread(() -> {
            try {
                AuctionScheduler.getInstance().start();
                new AuctionServer().start();
            } catch (Exception e) {
                System.out.println("[App] Server đã chạy trên máy này (port 9999 busy) — dùng Server đó.");
            }
        }, "embedded-server");
        serverThread.setDaemon(true);
        serverThread.start();

        // Chờ Server bind port xong trước khi Client kết nối
        try { Thread.sleep(800); } catch (InterruptedException ignored) {}
    }

    /**
     * Reset thời gian kết thúc của các phiên RUNNING/OPEN về 24 giờ tới.
     *
     * <p>Được gọi mỗi lần khởi động để tránh tình huống tất cả phiên
     * đã hết hạn khi app được bật lại sau một thời gian dừng.</p>
     */
    private void resetAuctionEndTimes() {
        try {
            java.sql.Connection conn = com.bidvault.DATA.DatabaseManager.getInstance().getConnection();
            try (java.sql.PreparedStatement ps = conn.prepareStatement(
                    "UPDATE auctions SET end_time = DATE_ADD(NOW(), INTERVAL 24 HOUR) " +
                    "WHERE status IN ('RUNNING', 'OPEN')")) {
                int rows = ps.executeUpdate();
                if (rows > 0) System.out.println("[App] Reset endTime cho " + rows + " phiên.");
            }
        } catch (Exception e) {
            System.err.println("[App] resetAuctionEndTimes lỗi: " + e.getMessage());
        }
    }

    /**
     * Điểm vào của ứng dụng — gọi {@link Application#launch(String...)} để khởi động JavaFX.
     *
     * @param args Tham số dòng lệnh (có thể truyền {@code server.host=...})
     */
    public static void main(String[] args) {
        launch(args);
    }
}
