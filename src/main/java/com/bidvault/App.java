package com.bidvault;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Entry point — cửa sổ kích thước mobile (390 × 844).
 * Chạy bằng:  mvn javafx:run
 */
public class App extends Application {

    @Override
    public void start(Stage stage) throws Exception {
        Parent root = FXMLLoader.load(
            getClass().getResource("/fxml/LoginMobile.fxml")
        );

        Scene scene = new Scene(root, 390, 844);

        stage.setTitle("BidVault Auction");
        stage.setScene(scene);
        stage.setResizable(false);   // giữ tỉ lệ mobile
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) { launch(args); }
}
