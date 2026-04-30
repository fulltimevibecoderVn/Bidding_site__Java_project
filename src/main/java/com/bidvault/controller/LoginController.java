package com.bidvault.controller;

import com.bidvault.model.Role;
import com.bidvault.model.User;
import com.bidvault.service.AuthService;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Controller cho màn hình đăng nhập.
 *
 * Luồng xử lý:
 *   1. Người dùng chọn vai trò (Bidder / Seller / Admin)
 *   2. Nhập username + password → nhấn Đăng nhập
 *   3. Gọi AuthService.login() trên background thread
 *   4a. Thành công → chuyển sang Dashboard tương ứng
 *   4b. Thất bại  → hiển thị thông báo lỗi cụ thể
 */
public class LoginController {

    /* ── FXML bindings ──────────────────────────── */
    @FXML private ToggleButton btnBidder;
    @FXML private ToggleButton btnSeller;
    @FXML private ToggleButton btnAdmin;

    @FXML private TextField     txtUsername;
    @FXML private PasswordField txtPassword;

    @FXML private Label  lblUsernameError;
    @FXML private Label  lblPasswordError;
    @FXML private HBox   errorBanner;
    @FXML private Label  lblGlobalError;

    @FXML private Button btnLogin;

    /* ── State ──────────────────────────────────── */
    private Role selectedRole = Role.BIDDER;
    private final AuthService authService = AuthService.getInstance();

    /* ══════════════════════════════════════════════
       initialize()  — gọi tự động sau khi FXML load
    ══════════════════════════════════════════════ */
    @FXML
    public void initialize() {
        btnBidder.setSelected(true);

        // Cho phép Enter kích hoạt đăng nhập
        txtPassword.setOnAction(e -> handleLogin());
        txtUsername.setOnAction(e -> txtPassword.requestFocus());

        // Xoá lỗi khi người dùng gõ lại
        txtUsername.textProperty().addListener((o, old, nv) -> clearFieldError(txtUsername, lblUsernameError));
        txtPassword.textProperty().addListener((o, old, nv) -> clearFieldError(txtPassword, lblPasswordError));
    }

    /* ══════════════════════════════════════════════
       Xử lý chọn vai trò
    ══════════════════════════════════════════════ */
    @FXML
    private void handleRoleSelect(javafx.event.ActionEvent e) {
        ToggleButton clicked = (ToggleButton) e.getSource();

        // Bỏ chọn các nút khác
        for (ToggleButton tb : new ToggleButton[]{btnBidder, btnSeller, btnAdmin}) {
            tb.setSelected(false);
            tb.getStyleClass().remove("role-btn-active");
        }

        clicked.setSelected(true);
        clicked.getStyleClass().add("role-btn-active");

        if (clicked == btnBidder) selectedRole = Role.BIDDER;
        else if (clicked == btnSeller) selectedRole = Role.SELLER;
        else selectedRole = Role.ADMIN;
    }

    /* ══════════════════════════════════════════════
       Xử lý đăng nhập
    ══════════════════════════════════════════════ */
    @FXML
    private void handleLogin() {
        if (!validateInputs()) return;

        String username = txtUsername.getText().trim();
        String password = txtPassword.getText();

        setLoadingState(true);

        // Gọi API trên background thread để không block UI
        Task<User> loginTask = new Task<>() {
            @Override
            protected User call() throws Exception {
                return authService.login(username, password, selectedRole);
            }
        };

        loginTask.setOnSucceeded(e -> {
            setLoadingState(false);
            navigateToDashboard(loginTask.getValue());
        });

        loginTask.setOnFailed(e -> {
            setLoadingState(false);
            Throwable ex = loginTask.getException();
            showGlobalError(ex.getMessage());
        });

        new Thread(loginTask, "login-thread").start();
    }

    /* ══════════════════════════════════════════════
       Validate đầu vào
    ══════════════════════════════════════════════ */
    private boolean validateInputs() {
        boolean valid = true;

        hideGlobalError();

        if (txtUsername.getText().isBlank()) {
            showFieldError(txtUsername, lblUsernameError, "Vui lòng nhập tên đăng nhập");
            valid = false;
        }

        if (txtPassword.getText().isBlank()) {
            showFieldError(txtPassword, lblPasswordError, "Vui lòng nhập mật khẩu");
            valid = false;
        }

        return valid;
    }

    /* ══════════════════════════════════════════════
       Hiển thị / ẩn lỗi
    ══════════════════════════════════════════════ */
    private void showFieldError(TextField field, Label errorLabel, String msg) {
        field.getStyleClass().add("error");
        errorLabel.setText(msg);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void clearFieldError(TextField field, Label errorLabel) {
        field.getStyleClass().remove("error");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private void showGlobalError(String msg) {
        lblGlobalError.setText(msg != null ? msg : "Đã xảy ra lỗi. Vui lòng thử lại.");
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);

        // Tự ẩn sau 5 giây
        PauseTransition pause = new PauseTransition(Duration.seconds(5));
        pause.setOnFinished(e -> hideGlobalError());
        pause.play();
    }

    private void hideGlobalError() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
    }

    /* ══════════════════════════════════════════════
       Trạng thái loading
    ══════════════════════════════════════════════ */
    private void setLoadingState(boolean loading) {
        Platform.runLater(() -> {
            btnLogin.setDisable(loading);
            btnLogin.setText(loading ? "Đang xác thực..." : "Đăng nhập");
            txtUsername.setDisable(loading);
            txtPassword.setDisable(loading);
        });
    }

    /* ══════════════════════════════════════════════
       Điều hướng sau khi đăng nhập thành công
    ══════════════════════════════════════════════ */
    private void navigateToDashboard(User user) {
        Platform.runLater(() -> {
            try {
                String fxml = switch (user.getRole()) {
                    case BIDDER -> "/fxml/BidderDashboard.fxml";
                    case SELLER -> "/fxml/SellerDashboard.fxml";
                    case ADMIN  -> "/fxml/AdminDashboard.fxml";
                };

                FXMLLoader loader = new FXMLLoader(getClass().getResource(fxml));
                Parent root = loader.load();

                // Truyền user sang controller tiếp theo
                DashboardController dashCtrl = loader.getController();
                dashCtrl.setCurrentUser(user);

                Stage stage = (Stage) btnLogin.getScene().getWindow();
                stage.setScene(new Scene(root, 1280, 800));
                stage.setTitle("BidVault — " + user.getUsername());
                stage.centerOnScreen();

            } catch (Exception ex) {
                showGlobalError("Không thể mở dashboard: " + ex.getMessage());
            }
        });
    }

    /* ══════════════════════════════════════════════
       Điều hướng sang màn hình đăng ký
    ══════════════════════════════════════════════ */
    @FXML
    private void handleRegister() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Register.fxml"));
            Stage stage = (Stage) btnLogin.getScene().getWindow();
            stage.setScene(new Scene(root, 900, 580));
        } catch (Exception ex) {
            showGlobalError("Không thể mở trang đăng ký.");
        }
    }

    /* ══════════════════════════════════════════════
       Quên mật khẩu
    ══════════════════════════════════════════════ */
    @FXML
    private void handleForgotPassword() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/ForgotPassword.fxml"));
            Stage stage = (Stage) btnLogin.getScene().getWindow();
            stage.setScene(new Scene(root, 520, 380));
        } catch (Exception ex) {
            showGlobalError("Không thể mở trang quên mật khẩu.");
        }
    }
}