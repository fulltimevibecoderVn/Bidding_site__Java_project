package com.bidvault.controller;

import javafx.scene.layout.StackPane;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.service.AuthService;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Controller màn hình đăng ký 3 bước (mobile style).
 *
 * Bước 1 — Thông tin cơ bản (họ, tên, email, username, password)
 * Bước 2 — Vai trò (Bidder / Seller) + thông tin bổ sung
 * Bước 3 — Xác nhận + điều khoản
 */
public class RegisterController {

    /* ── FXML ── status / nav ─────────────── */
    @FXML private Label  lblClock;
    @FXML private Label  lblStepTitle;
    @FXML private Label  lblStepPill;
    @FXML private Button btnBack;

    /* ── FXML ── progress dots ───────────── */
    @FXML private ProgressBar progressBar;
    @FXML private StackPane   dot1, dot2, dot3;
    @FXML private Label       dotLbl1, dotLbl2, dotLbl3;
    @FXML private Label       dotTxt1, dotTxt2, dotTxt3;

    /* ── FXML ── step panes ──────────────── */
    @FXML private VBox step1, step2, step3;

    /* ── FXML ── step 1 fields ───────────── */
    @FXML private TextField     txtFirstName, txtLastName;
    @FXML private TextField     txtEmail, txtUsername;
    @FXML private PasswordField txtPassword, txtConfirm;
    @FXML private TextField     txtPasswordVis, txtConfirmVis;
    @FXML private Button        btnEye1, btnEye2;
    @FXML private Rectangle     sb1, sb2, sb3, sb4;
    @FXML private Label         errFirstName, errLastName, errEmail,
                                 errUsername, errPassword, errConfirm;

    /* ── FXML ── step 2 fields ───────────── */
    @FXML private ToggleButton btnBidder, btnSeller;
    @FXML private Label        lblRoleDesc;
    @FXML private TextField    txtPhone, txtCity;

    /* ── FXML ── step 3 confirm labels ───── */
    @FXML private Label cName, cEmail, cUsername, cRole;

    /* ── FXML ── step 3 checks ───────────── */
    @FXML private ToggleButton chkTerms, chkNotify;

    /* ── FXML ── action buttons ──────────── */
    @FXML private Button btnNext, btnPrev;

    /* ── State ───────────────────────────── */
    private int    currentStep = 1;
    private UserRole selectedRole = UserRole.BIDDER;
    private boolean eye1Open = false, eye2Open = false;

    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    /* ══════════════════════════════════════
       initialize()
    ══════════════════════════════════════ */
    @FXML
    public void initialize() {
        // Đồng hồ
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));

        // Bidder mặc định
        btnBidder.setSelected(true);
        btnBidder.getStyleClass().add("role-card-on");

        // Realtime validation khi gõ
        txtPassword.textProperty().addListener((o, ov, nv) -> updateStrengthBar(nv));
        txtPasswordVis.textProperty().addListener((o, ov, nv) -> updateStrengthBar(nv));

        renderStep(1);
    }

    /* ══════════════════════════════════════
       Step rendering
    ══════════════════════════════════════ */
    private void renderStep(int step) {
        currentStep = step;

        // Titles
        String[] titles = {"", "Tạo tài khoản", "Thông tin bổ sung", "Xác nhận"};
        lblStepTitle.setText(titles[step]);
        lblStepPill.setText(step + " / 3");
        progressBar.setProgress(step / 3.0);

        // Dots
        StackPane[] dots = {null, dot1, dot2, dot3};
        Label[] lbls = {null, dotLbl1, dotLbl2, dotLbl3};
        Label[] txts = {null, dotTxt1, dotTxt2, dotTxt3};

        for (int i = 1; i <= 3; i++) {
            dots[i].getStyleClass().setAll(
                i < step ? "dot-done" : i == step ? "dot-active" : "dot-idle"
            );
            lbls[i].setText(i < step ? "✓" : String.valueOf(i));
            txts[i].getStyleClass().setAll(
                "dot-txt",
                i < step ? "dot-txt-done" : i == step ? "dot-txt-active" : ""
            );
        }

        // Panes
        show(step1, step == 1);
        show(step2, step == 2);
        show(step3, step == 3);

        // Back button
        show(btnPrev, step > 1);
        btnNext.setText(step == 3 ? "Hoàn tất đăng ký" : "Tiếp theo");
    }

    private void show(javafx.scene.Node n, boolean visible) {
        n.setVisible(visible);
        n.setManaged(visible);
    }

    /* ══════════════════════════════════════
       Navigation
    ══════════════════════════════════════ */
    @FXML
    private void onNext() {
        if (currentStep == 1 && !validateStep1()) return;
        if (currentStep == 2) fillConfirm();
        if (currentStep == 3) { submit(); return; }
        renderStep(currentStep + 1);
    }

    @FXML
    private void onBack() {
        if (currentStep > 1) renderStep(currentStep - 1);
        else goToLogin();
    }

    /* ══════════════════════════════════════
       Step 1 — Validate
    ══════════════════════════════════════ */
    private boolean validateStep1() {
        boolean ok = true;

        ok &= require(txtFirstName, errFirstName, "Vui lòng nhập họ");
        ok &= require(txtLastName,  errLastName,  "Vui lòng nhập tên");

        String email = txtEmail.getText().trim();
        if (email.isBlank()) {
            showErr(txtEmail, errEmail, "Vui lòng nhập email"); ok = false;
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            showErr(txtEmail, errEmail, "Email không hợp lệ"); ok = false;
        } else { clearErr(txtEmail, errEmail); }

        String un = txtUsername.getText().trim();
        if (un.length() < 4 || un.contains(" ")) {
            showErr(txtUsername, errUsername, "Tối thiểu 4 ký tự, không dấu cách"); ok = false;
        } else { clearErr(txtUsername, errUsername); }

        String pw = eye1Open ? txtPasswordVis.getText() : txtPassword.getText();
        if (pw.length() < 8) {
            showErr(eye1Open ? txtPasswordVis : txtPassword, errPassword,
                    "Mật khẩu tối thiểu 8 ký tự"); ok = false;
        } else { clearErr(txtPassword, errPassword); clearErr(txtPasswordVis, errPassword); }

        String pw2 = eye2Open ? txtConfirmVis.getText() : txtConfirm.getText();
        if (!pw2.equals(pw)) {
            showErr(eye2Open ? txtConfirmVis : txtConfirm, errConfirm,
                    "Mật khẩu không khớp"); ok = false;
        } else { clearErr(txtConfirm, errConfirm); clearErr(txtConfirmVis, errConfirm); }

        return ok;
    }

    private boolean require(TextField f, Label err, String msg) {
        if (f.getText().isBlank()) { showErr(f, err, msg); return false; }
        clearErr(f, err); return true;
    }

    private void showErr(TextField f, Label lbl, String msg) {
        f.getStyleClass().remove("input-ok");
        if (!f.getStyleClass().contains("input-error")) f.getStyleClass().add("input-error");
        lbl.setText(msg); lbl.setVisible(true); lbl.setManaged(true);
    }

    private void clearErr(TextField f, Label lbl) {
        f.getStyleClass().remove("input-error");
        lbl.setVisible(false); lbl.setManaged(false);
    }

    /* ── Password strength ─────────────── */
    private void updateStrengthBar(String pw) {
        int score = 0;
        if (pw.length() >= 8)            score++;
        if (pw.matches(".*[A-Z].*"))     score++;
        if (pw.matches(".*[0-9].*"))     score++;
        if (pw.matches(".*[^A-Za-z0-9].*")) score++;

        String[] styles = {"seg-idle", "seg-weak", "seg-fair", "seg-good", "seg-strong"};
        Rectangle[] segs = {sb1, sb2, sb3, sb4};
        String active = score > 0 ? styles[score] : "seg-idle";

        for (int i = 0; i < 4; i++) {
            segs[i].getStyleClass().setAll(i < score ? active : "seg-idle");
        }
    }

    /* ── Eye toggles ───────────────────── */
    @FXML
    private void onToggleEye1() {
        eye1Open = !eye1Open;
        toggleEyePair(txtPassword, txtPasswordVis, btnEye1, eye1Open);
    }

    @FXML
    private void onToggleEye2() {
        eye2Open = !eye2Open;
        toggleEyePair(txtConfirm, txtConfirmVis, btnEye2, eye2Open);
    }

    private void toggleEyePair(PasswordField pf, TextField tf, Button btn, boolean open) {
        if (open) {
            tf.setText(pf.getText());
            pf.setVisible(false); pf.setManaged(false);
            tf.setVisible(true);  tf.setManaged(true);
            tf.requestFocus();
        } else {
            pf.setText(tf.getText());
            tf.setVisible(false); tf.setManaged(false);
            pf.setVisible(true);  pf.setManaged(true);
            pf.requestFocus();
        }
        btn.setText(open ? "◉" : "◎");
    }

    /* ══════════════════════════════════════
       Step 2 — Role selector
    ══════════════════════════════════════ */
    @FXML
    private void onRoleSelect(javafx.event.ActionEvent e) {
        ToggleButton clicked = (ToggleButton) e.getSource();
        for (ToggleButton tb : new ToggleButton[]{btnBidder, btnSeller}) {
            tb.setSelected(false);
            tb.getStyleClass().remove("role-card-on");
        }
        clicked.setSelected(true);
        clicked.getStyleClass().add("role-card-on");

        if (clicked == btnBidder) {
            selectedRole = UserRole.BIDDER;
            lblRoleDesc.setText("Tham gia và đặt giá các phiên đấu giá trực tuyến.");
        } else {
            selectedRole = UserRole.SELLER;
            lblRoleDesc.setText("Đăng sản phẩm và tổ chức phiên đấu giá của riêng bạn.");
        }
    }

    /* ══════════════════════════════════════
       Step 3 — Fill confirm + toggle terms
    ══════════════════════════════════════ */
    private void fillConfirm() {
        String fn = txtFirstName.getText().trim();
        String ln = txtLastName.getText().trim();
        cName.setText(fn + " " + ln);
        cEmail.setText(txtEmail.getText().trim());
        cUsername.setText(txtUsername.getText().trim());
        cRole.setText(selectedRole == UserRole.BIDDER ? "Bidder" : "Seller");
    }

    @FXML private void onToggleTerms() {}  // ToggleButton handles state automatically
    @FXML private void onTerms()   { /* open terms dialog / webview */ }
    @FXML private void onPrivacy() { /* open privacy dialog / webview */ }

    /* ══════════════════════════════════════
       Submit (step 3)
    ══════════════════════════════════════ */
    private void submit() {
        if (!chkTerms.isSelected()) {
            showAlert("Vui lòng đồng ý Điều khoản dịch vụ trước khi đăng ký.");
            return;
        }

        btnNext.setDisable(true);
        btnNext.setText("Đang tạo tài khoản...");

        String password = eye1Open ? txtPasswordVis.getText() : txtPassword.getText();

        Task<Void> task = new Task<>() {
            @Override protected Void call() throws Exception {
                AuthService.getInstance().register(
                    txtFirstName.getText().trim(),
                    txtLastName.getText().trim(),
                    txtEmail.getText().trim(),
                    txtUsername.getText().trim(),
                    password,
                    selectedRole,
                    txtPhone.getText().trim(),
                    txtCity.getText().trim()
                );
                return null;
            }
        };

        task.setOnSucceeded(e -> Platform.runLater(() -> goToLogin()));
        task.setOnFailed(e -> Platform.runLater(() -> {
            btnNext.setDisable(false);
            btnNext.setText("Hoàn tất đăng ký");
            showAlert(task.getException().getMessage());
        }));

        new Thread(task, "register-thread").start();
    }

    /* ══════════════════════════════════════
       Navigation helpers
    ══════════════════════════════════════ */
    @FXML
    private void onGoLogin() { goToLogin(); }

    private void goToLogin() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/LoginMobile.fxml"));
            Stage stage = (Stage) btnNext.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            showAlert("Không thể mở trang đăng nhập: " + ex.getMessage());
        }
    }

    private void showAlert(String msg) {
        Alert alert = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
