package com.bidvault;

import com.bidvault.networking.AuctionServer;
import com.bidvault.networking.ServerClient;
import com.bidvault.service.AuctionScheduler;
import com.bidvault.util.SeedData;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Lớp App — điểm khởi động của ứng dụng BidVault.
 *
 * <p><b>JavaFX Application:</b> Kế thừa {@link Application}, overrride start(Stage).
 * JavaFX runtime gọi main() → launch() → init() → start() → (running) → stop().
 * start() là nơi thiết lập UI và kết nối.</p>
 *
 * <p><b>Kiến trúc nhúng (Embedded Server):</b>
 * Server và Client chạy trong cùng 1 JVM process.
 * Instance đầu tiên khởi động: bind Port 9999 → chạy server.
 * Instance tiếp theo: port 9999 đã bị bind → IOException → bỏ qua, kết nối vào server đó.
 * Kết quả: có thể chạy nhiều cửa sổ app cùng lúc, dùng chung 1 server.</p>
 *
 * <p><b>Thứ tự khởi động:</b>
 * <pre>
 *   1. SeedData.run()           — Tạo dữ liệu mẫu trong DB (admin, sản phẩm...)
 *   2. startEmbeddedServer()    — Khởi động server trong background thread
 *   3. Thread.sleep(800ms)      — Chờ server bind port xong
 *   4. ServerClient.connect()   — Client kết nối vào server (thử 3 lần)
 *   5. Hiển thị Login.fxml      — Người dùng bắt đầu tương tác
 * </pre>
 * </p>
 */
public class App extends Application {

    /**
     * Phương thức khởi động JavaFX — được JavaFX runtime gọi tự động sau launch().
     *
     * <p>Chạy trên JavaFX Application Thread (UI thread).
     * Không nên block lâu ở đây — đó là lý do server chạy trên background thread riêng.</p>
     *
     * @param stage Stage chính — cửa sổ chính của ứng dụng (JavaFX cung cấp sẵn)
     * @throws Exception nếu không load được Login.fxml hoặc lỗi khởi tạo
     */
    @Override
    public void start(Stage stage) throws Exception {
        // [1] Seed dữ liệu mẫu vào DB (admin account, sample items...)
        // Chỉ thêm nếu chưa có (idempotent — gọi nhiều lần vẫn an toàn)
        SeedData.run();

        // [2] Khởi động embedded server trong background thread
        // Nếu server đã chạy (port bận) → bỏ qua, kết nối vào server đó
        startEmbeddedServer();

        // [3] Kết nối Client vào server — thử tối đa 3 lần
        // Cần nhiều lần vì server cần thời gian bind port (chạy async)
        String serverHost = System.getProperty("server.host", "localhost");
        // System.getProperty: đọc từ JVM args (-Dserver.host=192.168.1.100)
        // Mặc định "localhost" nếu không có arg — dùng khi chạy demo đơn giản

        boolean networkMode = false;
        for (int i = 0; i < 3; i++) {
            networkMode = ServerClient.getInstance().connect(serverHost, 9999);
            if (networkMode) break; // Kết nối thành công → thoát vòng lặp
            try {
                Thread.sleep(500); // Chờ 500ms trước lần thử tiếp theo
            } catch (InterruptedException ignored) {}
        }
        // Log chế độ hoạt động để debug
        System.out.println("[App] Chế độ: " + (networkMode
                ? "NETWORK (" + serverHost + ":9999)" : "LOCAL"));

        // [4] Đăng ký sự kiện đóng cửa sổ — ngắt kết nối server khi user đóng app
        stage.setOnCloseRequest(e -> ServerClient.getInstance().disconnect());

        // [5] Load giao diện Login.fxml và hiển thị
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
        // getClass().getResource(): đọc file FXML từ classpath (resources folder)

        Scene scene = new Scene(loader.load(), 900, 620); // Kích thước mặc định 900×620
        stage.setTitle("BidVault System");                // Tiêu đề cửa sổ
        stage.setScene(scene);                            // Gán Scene vào Stage
        stage.setMinWidth(900);                           // Ngăn thu nhỏ quá mức — UI bị vỡ
        stage.setMinHeight(620);
        stage.show();                                     // Hiển thị cửa sổ
    }

    /**
     * Khởi động AuctionServer trong background thread (daemon).
     *
     * <p><b>Tại sao background thread?</b>
     * AuctionServer.start() có vòng lặp vô hạn (while(true) accept()).
     * Nếu gọi trực tiếp trên UI thread → UI bị block → app đóng băng.
     * Chạy trên daemon thread → server chạy ngầm, UI thread tự do.</p>
     *
     * <p><b>"Address already in use":</b>
     * Khi instance thứ 2 cố bind Port 9999 → BindException → bị catch → bỏ qua.
     * Instance thứ 2 sẽ kết nối vào server của instance thứ 1 ở bước tiếp theo.</p>
     *
     * <p><b>Thread.sleep(800ms):</b>
     * Sau khi start thread server, phải chờ server bind port xong.
     * Nếu client kết nối ngay → server chưa ready → ConnectionRefused.
     * 800ms là thời gian ước tính đủ để server init xong.</p>
     */
    private void startEmbeddedServer() {
        Thread serverThread = new Thread(() -> {
            try {
                AuctionScheduler.getInstance().start(); // Khởi động scheduler tự động đóng phiên
                new AuctionServer().start();            // Bắt đầu lắng nghe Port 9999 (blocking)
            } catch (Exception e) {
                // BindException hoặc lỗi khác khi bind port
                // Thường xảy ra khi port đã bị instance khác chiếm
                System.out.println("[App] Server đã chạy trên máy này (port 9999 busy) — dùng Server đó.");
            }
        }, "embedded-server"); // Đặt tên thread để debug

        serverThread.setDaemon(true); // Daemon: JVM tắt thread này khi app đóng (không block shutdown)
        serverThread.start();         // Chạy server trong nền

        // Chờ server bind port xong trước khi client kết nối
        try {
            Thread.sleep(800); // 800ms — đủ để server init + bind port + sẵn sàng accept()
        } catch (InterruptedException ignored) {}
    }

    /**
     * Điểm vào của ứng dụng (hàm main).
     *
     * <p>{@link Application#launch(String...)} là entry point của JavaFX:
     * <ol>
     *   <li>Tạo instance của App (class chứa hàm main)</li>
     *   <li>Gọi init() (có thể override để load resources)</li>
     *   <li>Tạo primary Stage</li>
     *   <li>Gọi start(stage) → hiển thị UI</li>
     * </ol>
     * </p>
     *
     * <p>Có thể truyền JVM args: {@code -Dserver.host=192.168.1.100}
     * để kết nối server trên máy khác trong cùng mạng LAN.</p>
     *
     * @param args Tham số dòng lệnh (truyền vào launch() rồi vào Application)
     */
    public static void main(String[] args) {
        launch(args); // JavaFX entry point — khởi động Application lifecycle
    }
}
