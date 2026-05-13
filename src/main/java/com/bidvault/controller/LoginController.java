package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.*;
import com.bidvault.service.AuthService;
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.NETWORKING.Response;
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

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Controller cho màn hình đăng nhập dạng mobile app.
 *
 * Stage size nên đặt 390 × 844 (iPhone 14 ratio)
 * hoặc 360 × 780 (Android standard)
 */
public class LoginController {

    /* ── FXML bindings ──────────────────────────── */
    @FXML private Label         lblClock;

    @FXML private ToggleButton  btnBidder;
    @FXML private ToggleButton  btnSeller;
    @FXML private ToggleButton  btnAdmin;

    @FXML private TextField     txtUsername;
    @FXML private PasswordField txtPassword;
    @FXML private TextField     txtPasswordVisible;  // dùng khi toggle eye

    @FXML private Label  lblUserErr;
    @FXML private Label  lblPassErr;
    @FXML private HBox   errBanner;
    @FXML private Label  lblErrMsg;

    @FXML private Button btnLogin;
    @FXML private Button btnEye;

    /* ── State ──────────────────────────────────── */
    private UserRole   selectedRole = UserRole.BIDDER;
    private boolean eyeOpen      = false;
    private PauseTransition bannerTimer;
    private final AuthService authService = AuthService.getInstance();

    /* ═
       initialize()
    ══════════════════════════════════════════════ */
    @FXML
    public void initialize() {
        btnBidder.setSelected(true);
        applyRoleStyle(btnBidder);

        updateClock();

        txtPassword.setOnAction(e -> onLogin());
        txtPasswordVisible.setOnAction(e -> onLogin());
        txtUsername.setOnAction(e -> txtPassword.requestFocus());

        txtUsername.textProperty().addListener((o, ov, nv) -> clearFieldErr(txtUsername, lblUserErr));
        txtPassword.textProperty().addListener((o, ov, nv) -> clearFieldErr(txtPassword, lblPassErr));

        bannerTimer = new PauseTransition(Duration.seconds(4));
        bannerTimer.setOnFinished(e -> hideBanner());
    }

    /* ── Đồng hồ ───────────────────────────────── */
    private void updateClock() {
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm"));
        if (lblClock != null) lblClock.setText(time);
    }

    /* Role selector */
    @FXML
    private void onRoleSelect(javafx.event.ActionEvent e) {
        ToggleButton clicked = (ToggleButton) e.getSource();

        for (ToggleButton tb : new ToggleButton[]{btnBidder, btnSeller, btnAdmin}) {
            tb.setSelected(false);
            tb.getStyleClass().removeAll("role-tab-on");
        }
        clicked.setSelected(true);
        applyRoleStyle(clicked);

        if      (clicked == btnBidder) selectedRole = UserRole.BIDDER;
        else if (clicked == btnSeller) selectedRole = UserRole.SELLER;
        else                           selectedRole = UserRole.ADMIN;
    }

    private void applyRoleStyle(ToggleButton btn) {
        if (!btn.getStyleClass().contains("role-tab-on"))
            btn.getStyleClass().add("role-tab-on");
    }

    /* ══════════════════════════════════════════════
       Eye toggle (show/hide password)
    ══════════════════════════════════════════════ */
    @FXML
    private void onToggleEye() {
        eyeOpen = !eyeOpen;

        if (eyeOpen) {
            txtPasswordVisible.setText(txtPassword.getText());
            txtPassword.setVisible(false);    txtPassword.setManaged(false);
            txtPasswordVisible.setVisible(true); txtPasswordVisible.setManaged(true);
            txtPasswordVisible.requestFocus();
            btnEye.setText("◉");
        } else {
            txtPassword.setText(txtPasswordVisible.getText());
            txtPasswordVisible.setVisible(false); txtPasswordVisible.setManaged(false);
            txtPassword.setVisible(true);    txtPassword.setManaged(true);
            txtPassword.requestFocus();
            btnEye.setText("◎");
        }
    }

    /* ══════════════════════════════════════════════
       Login
    ══════════════════════════════════════════════ */
    @FXML
    private void onLogin() {
        if (!validate()) return;

        String username = txtUsername.getText().trim();
        String password = eyeOpen
                ? txtPasswordVisible.getText()
                : txtPassword.getText();

        setLoading(true);

        Task<User> task = new Task<>() {
            @Override protected User call() throws Exception {
                // Gửi LOGIN qua Socket đến Server (để Server biết currentUser)
                // Nếu không có Server → ServerClient tự fallback về local
                Response res = ServerClient.getInstance().login(username, password, selectedRole);
                if (!res.isSuccess()) throw new RuntimeException(res.getMessage());
                return (User) res.getData();
            }
        };

        task.setOnSucceeded(e -> {
            setLoading(false);
            navigateToDashboard(task.getValue());
        });
        task.setOnFailed(e -> {
            setLoading(false);
            showBanner(task.getException().getMessage());
        });

        new Thread(task, "login-thread").start();
    }

    /* ── Validate ──────────────────────────────── */
    private boolean validate() {
        hideBanner();
        boolean ok = true;

        if (txtUsername.getText().isBlank()) {
            showFieldErr(txtUsername, lblUserErr, "Vui lòng nhập tên đăng nhập");
            ok = false;
        }

        String pw = eyeOpen ? txtPasswordVisible.getText() : txtPassword.getText();
        if (pw.isBlank()) {
            showFieldErr(eyeOpen ? txtPasswordVisible : txtPassword,
                    lblPassErr, "Vui lòng nhập mật khẩu");
            ok = false;
        }
        return ok;
    }

    /* ── Field error helpers ───────────────────── */
    private void showFieldErr(TextField f, Label lbl, String msg) {
        f.getStyleClass().add("input-error");
        lbl.setText(msg); lbl.setVisible(true); lbl.setManaged(true);
    }

    private void clearFieldErr(TextField f, Label lbl) {
        f.getStyleClass().remove("input-error");
        lbl.setVisible(false); lbl.setManaged(false);
    }

    /* ── Banner error ──────────────────────────── */
    private void showBanner(String msg) {
        Platform.runLater(() -> {
            lblErrMsg.setText(msg != null ? msg : "Đã xảy ra lỗi. Vui lòng thử lại.");
            errBanner.setVisible(true); errBanner.setManaged(true);
            bannerTimer.playFromStart();
        });
    }

    private void hideBanner() {
        errBanner.setVisible(false); errBanner.setManaged(false);
    }

    /* ── Loading state ─────────────────────────── */
    private void setLoading(boolean on) {
        Platform.runLater(() -> {
            btnLogin.setDisable(on);
            btnLogin.setText(on ? "Đang xác thực..." : "Đăng nhập");
            txtUsername.setDisable(on);
            txtPassword.setDisable(on);
        });
    }

    /* ══════════════════════════════════════════════
       Navigation
    ══════════════════════════════════════════════ */
    private void navigateToDashboard(User user) {
        Platform.runLater(() -> {
            try {
                String fxml;

                switch (user.getRole()) {
                    case SELLER:
                        fxml = "/fxml/ManageItems.fxml";
                        break;

                    case ADMIN:
                        fxml = "/fxml/AdminAuctions.fxml";
                        break;

                    default:
                        fxml = "/fxml/Dashboard.fxml";
                }

                FXMLLoader loader = new FXMLLoader(getClass().getResource(fxml));
                Parent root = loader.load();

                Object controller = loader.getController();

                if (controller instanceof DashboardController dc) {
                    dc.setCurrentUser(user);
                }

                Stage stage = (Stage) btnLogin.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
                stage.show();

            } catch (Exception ex) {
                ex.printStackTrace();
                showBanner("Không thể mở dashboard");
            }
        });
    }

    @FXML private void onForgot()   { /* TODO: ForgotPassword screen */ }

    @FXML
    private void onRegister() {
        System.out.println("Bấm nút đăng ký");

        try {
            Parent root = FXMLLoader.load(
                    getClass().getResource("/fxml/RegisterMobile.fxml")
            );

            Stage stage = (Stage) btnLogin.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));

        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}