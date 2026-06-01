package com.bidvault.controller;

import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.service.AuthService;
import com.bidvault.networking.ServerClient;
import com.bidvault.networking.Response;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;

public class LoginController {

    @FXML private TextField     txtUsername;

    @FXML private PasswordField txtPassword;

    @FXML private Label         lblError;

    @FXML private Button        btnLogin;

    private final AuthService authService = AuthService.getInstance();

    @FXML
    public void initialize() {

        if (txtPassword != null) txtPassword.setOnAction(e -> onLogin());

        if (txtUsername != null) txtUsername.setOnAction(e -> {
            if (txtPassword != null) txtPassword.requestFocus();
        });

        if (lblError != null) {
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    @FXML
    private void onLogin() {
        if (txtUsername == null || txtPassword == null) return;

        String username = txtUsername.getText().trim();
        String password = txtPassword.getText();

        if (username.isBlank()) { showError("Vui lòng nhập tên đăng nhập"); return; }
        if (password.isBlank()) { showError("Vui lòng nhập mật khẩu"); return; }

        hideError();
        setLoading(true);

        Task<User> task = new Task<>() {
            @Override
            protected User call() throws Exception {

                for (UserRole role : new UserRole[]{UserRole.BIDDER, UserRole.SELLER, UserRole.ADMIN}) {
                    Response res = ServerClient.getInstance().login(username, password, role);

                    if (res.isSuccess() && res.getData() instanceof User u) return u;
                }

                throw new RuntimeException("Sai tên đăng nhập hoặc mật khẩu");
            }
        };

        task.setOnSucceeded(e -> {
            setLoading(false);
            navigateToShell(task.getValue());
        });

        task.setOnFailed(e -> {
            setLoading(false);
            showError(task.getException().getMessage());
        });

        new Thread(task, "login-thread").start();
    }

    @FXML
    private void onRegister() {
        try {

            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Register.fxml"));
            Stage stage = getStage();
            if (stage != null) {
                stage.setScene(new Scene(root, 900, 620));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private void navigateToShell(User user) {
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainShell.fxml"));
                Parent root = loader.load();

                MainShellController ctrl = loader.getController();
                ctrl.setCurrentUser(user);

                Stage stage = getStage();
                if (stage != null) {
                    stage.setScene(new Scene(root, 1100, 700));
                    stage.setMinWidth(900);
                    stage.setMinHeight(600);
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                showError("Không thể mở dashboard");
            }
        });
    }

    private Stage getStage() {

        if (btnLogin  != null && btnLogin.getScene()   != null) return (Stage) btnLogin.getScene().getWindow();
        if (txtUsername != null && txtUsername.getScene() != null) return (Stage) txtUsername.getScene().getWindow();
        if (txtPassword != null && txtPassword.getScene() != null) return (Stage) txtPassword.getScene().getWindow();
        if (lblError  != null && lblError.getScene()   != null) return (Stage) lblError.getScene().getWindow();
        return null;
    }

    private void showError(String msg) {
        Platform.runLater(() -> {
            if (lblError != null) {
                lblError.setText(msg != null ? msg : "Đã xảy ra lỗi");
                lblError.setVisible(true);
                lblError.setManaged(true);
            }
        });
    }

    private void hideError() {
        if (lblError != null) {
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    private void setLoading(boolean on) {
        Platform.runLater(() -> {
            if (btnLogin != null) {
                btnLogin.setDisable(on);
                btnLogin.setText(on ? "Đang xác thực..." : "Đăng nhập");
            }

            if (txtUsername != null) txtUsername.setDisable(on);
            if (txtPassword != null) txtPassword.setDisable(on);
        });
    }
}
