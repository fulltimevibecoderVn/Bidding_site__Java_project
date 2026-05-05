package org.example;

import com.bidding.SERVER_SIDE.AuctionServer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * MainApp - Entry point của ứng dụng JavaFX
 *
 * Khởi động Server và Client GUI
 */
public class MainApp extends Application {

    private static final String APP_TITLE = "Auction System - Hệ thống đấu giá trực tuyến";
    private static final int WINDOW_WIDTH = 1200;
    private static final int WINDOW_HEIGHT = 800;
    private static final int SERVER_PORT = 12345;

    private AuctionServer server;

    @Override
    public void start(Stage primaryStage) {
        try {
            startServer();

            // ← đổi main.fxml thành login.fxml
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/login.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root, WINDOW_WIDTH, WINDOW_HEIGHT);

            // CSS — chỉ add nếu file tồn tại, tránh NullPointerException
            var css = getClass().getResource("/css/style.css");
            if (css != null) {
                scene.getStylesheets().add(css.toExternalForm());
            }

            primaryStage.setTitle(APP_TITLE);
            primaryStage.setScene(scene);
            primaryStage.setMinWidth(1000);
            primaryStage.setMinHeight(600);
            primaryStage.setOnCloseRequest(event -> shutdown());
            // Fix font tiếng Việt
            System.setProperty("file.encoding", "UTF-8");
            System.setProperty("stdout.encoding", "UTF-8");
            primaryStage.show();

        } catch (IOException e) {
            System.err.println(" Error loading FXML: " + e.getMessage());
            e.printStackTrace();
            Platform.exit();
        }
    }

    /**
     * Khởi động Auction Server
     */
    private void startServer() {
        Thread serverThread = new Thread(() -> {
            server = new AuctionServer(SERVER_PORT);
            server.start();
            System.out.println("Server started on port " + SERVER_PORT);
        });
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Cleanup khi thoát ứng dụng
     */
    private void shutdown() {
        System.out.println("Shutting down application...");

        if (server != null) {
            server.stop();
        }

        Platform.exit();
        System.exit(0);
    }

    @Override
    public void stop() {
        shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}