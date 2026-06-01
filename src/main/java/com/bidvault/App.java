package com.bidvault;

import com.bidvault.networking.AuctionServer;
import com.bidvault.networking.ServerClient;
import com.bidvault.service.AuctionScheduler;
import com.bidvault.util.SeedData;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    @Override
    public void start(Stage stage) throws Exception {

        SeedData.run();

        startEmbeddedServer();

        String serverHost = System.getProperty("server.host", "localhost");

        boolean networkMode = false;
        for (int i = 0; i < 3; i++) {
            networkMode = ServerClient.getInstance().connect(serverHost, 9999);
            if (networkMode) break;
            try {
                Thread.sleep(500);
            } catch (InterruptedException ignored) {}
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

        try {
            Thread.sleep(800);
        } catch (InterruptedException ignored) {}
    }

    public static void main(String[] args) {
        launch(args);
    }
}
