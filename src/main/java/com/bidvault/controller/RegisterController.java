package com.bidvault.controller;

import com.bidvault.domain.user.UserRole;
import com.bidvault.service.AuthService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;

public class RegisterController {

    @FXML private TextField     txtFullName;

    @FXML private TextField     txtUsername;

    @FXML private TextField     txtEmail;

    @FXML private PasswordField txtPassword;

    @FXML private PasswordField txtConfirm;

    @FXML private ComboBox<String> cmbRole;

    @FXML private Label         lblError;

    @FXML private Button        btnRegister;

    private final AuthService authService = AuthService.getInstance();

    @FXML
    public void initialize() {
        if (cmbRole != null) {
            cmbRole.getItems().addAll("Bidder", "Seller");
            cmbRole.getSelectionModel().selectFirst();
        }
        if (lblError != null) {
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    @FXML
    private void onRegister() {
        if (!validate()) return;

        String fullName  = txtFullName  != null ? txtFullName.getText().trim()  : "";
        String username  = txtUsername  != null ? txtUsername.getText().trim()   : "";
        String email     = txtEmail     != null ? txtEmail.getText().trim()      : "";
        String password  = txtPassword  != null ? txtPassword.getText()          : "";
        String roleStr   = cmbRole      != null ? cmbRole.getValue()             : "Bidder";

        UserRole role = "Seller".equals(roleStr) ? UserRole.SELLER : UserRole.BIDDER;

        setLoading(true);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {

                String[] nameParts = fullName.split(" ", 2);
                String firstName = nameParts[0];
                String lastName  = nameParts.length > 1 ? nameParts[1] : "";

                authService.register(firstName, lastName, email, username, password, role, "", "");

                return null;
            }
        };

        task.setOnSucceeded(e -> {
            setLoading(false);
            Platform.runLater(this::goToLogin);
        });

        task.setOnFailed(e -> {
            setLoading(false);
            showError(task.getException().getMessage());
        });

        new Thread(task, "register-thread").start();
    }

    @FXML
    private void onBackToLogin() {
        goToLogin();
    }

    private boolean validate() {
        hideError();

        if (txtFullName != null && txtFullName.getText().isBlank()) {
            showError("Vui lòng nhập họ tên"); return false;
        }
        if (txtUsername != null && txtUsername.getText().isBlank()) {
            showError("Vui lòng nhập username"); return false;
        }
        if (txtEmail != null && txtEmail.getText().isBlank()) {
            showError("Vui lòng nhập email"); return false;
        }
        if (txtPassword != null && txtPassword.getText().isBlank()) {
            showError("Vui lòng nhập mật khẩu"); return false;
        }

        if (txtConfirm != null && !txtConfirm.getText().equals(txtPassword.getText())) {
            showError("Mật khẩu xác nhận không khớp"); return false;
        }
        return true;
    }

    private void goToLogin() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Login.fxml"));
            Stage stage = getStage();
            if (stage != null) stage.setScene(new Scene(root, 900, 620));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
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
            if (btnRegister != null) {
                btnRegister.setDisable(on);
                btnRegister.setText(on ? "Đang xử lý..." : "Tạo tài khoản");
            }
        });
    }

    private Stage getStage() {
        try {
            if (btnRegister != null && btnRegister.getScene() != null)
                return (Stage) btnRegister.getScene().getWindow();
            if (lblError != null && lblError.getScene() != null)
                return (Stage) lblError.getScene().getWindow();
        } catch (Exception ignored) {}
        return null;
    }
}
