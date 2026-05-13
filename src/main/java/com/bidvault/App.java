package com.bidvault;

import com.bidvault.NETWORKING.AuctionServer;
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.service.AuctionScheduler;
import com.bidvault.util.SeedData;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    public static final double APP_WIDTH  = 390;
    public static final double APP_HEIGHT = 844;

    @Override
    public void start(Stage stage) throws Exception {

        SeedData.run();
        resetAuctionEndTimes();

        // ── Khởi động Server nhúng trong cùng process ──────────────────────
        // Cả 2 client đều kết nối vào Server này → broadcast realtime hoạt động
        startEmbeddedServer();

        // Kết nối Client đến Server vừa khởi động
        String serverHost = System.getProperty("server.host", "localhost");
        // Thử kết nối tối đa 3 lần (Server cần thời gian bind port)
        boolean networkMode = false;
        for (int i = 0; i < 3; i++) {
            networkMode = ServerClient.getInstance().connect(serverHost, 9999);
            if (networkMode) break;
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
        }
        System.out.println("[App] Chế độ: " + (networkMode
                ? "NETWORK (" + serverHost + ":9999)" : "LOCAL"));

        stage.setOnCloseRequest(e -> ServerClient.getInstance().disconnect());

        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/LoginMobile.fxml"));
        Scene scene = new Scene(loader.load(), APP_WIDTH, APP_HEIGHT);
        stage.setTitle("BidVault System");
        stage.setScene(scene);
        stage.setResizable(false);
        stage.show();
    }

    /**
     * Khởi động AuctionServer trong background thread.
     * Chỉ instance đầu tiên mới bind được port — các instance sau
     * sẽ bị "Address already in use" và tự động dùng Server đang chạy.
     */
    private void startEmbeddedServer() {
        Thread serverThread = new Thread(() -> {
            try {
                AuctionScheduler.getInstance().start();
                new AuctionServer().start();
            } catch (Exception e) {
                // Port đã bị chiếm → instance khác đang chạy Server, bỏ qua
                System.out.println("[App] Server đã chạy trên máy này (port 9999 busy) — dùng Server đó.");
            }
        }, "embedded-server");
        serverThread.setDaemon(true);
        serverThread.start();

        // Chờ Server bind port xong
        try { Thread.sleep(800); } catch (InterruptedException ignored) {}
    }

    private void resetAuctionEndTimes() {
        try {
            java.sql.Connection conn =
                    com.bidvault.DATA.DatabaseManager.getInstance().getConnection();
            // MySQL syntax: DATE_ADD(NOW(), INTERVAL 24 HOUR)
            try (java.sql.PreparedStatement ps = conn.prepareStatement(
                    "UPDATE auctions SET end_time = DATE_ADD(NOW(), INTERVAL 24 HOUR) " +
                    "WHERE status IN ('RUNNING', 'OPEN')")) {
                int rows = ps.executeUpdate();
                if (rows > 0)
                    System.out.println("[App] Reset endTime cho " + rows + " phien.");
            }
        } catch (Exception e) {
            System.err.println("[App] resetAuctionEndTimes error: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
