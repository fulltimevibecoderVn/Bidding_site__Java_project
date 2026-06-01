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

/**
 * Controller cho màn hình đăng ký tài khoản (Register.fxml).
 *
 * <p><b>Vai trò:</b> Xử lý toàn bộ luồng đăng ký:
 * validate input → gọi AuthService.register() → chuyển về Login.</p>
 *
 * <p><b>Validation:</b> Kiểm tra từng field theo thứ tự (fail-fast):
 * fullName → username → email → password → confirm.
 * Nếu 1 field sai → hiển thị lỗi ngay, không tiếp tục.</p>
 *
 * <p><b>Tách họ và tên từ fullName:</b>
 * AuthService.register() nhận firstName và lastName riêng.
 * Controller tách bằng split(" ", 2) — từ đầu tiên là firstName, phần còn lại là lastName.</p>
 */
public class RegisterController {

    // ─── FXML fields — inject từ Register.fxml ────────────────────────

    /** Ô nhập họ tên đầy đủ (ví dụ: "Nguyễn Văn An"). */
    @FXML private TextField     txtFullName;

    /** Ô nhập tên đăng nhập (username phải duy nhất trong hệ thống). */
    @FXML private TextField     txtUsername;

    /** Ô nhập địa chỉ email. */
    @FXML private TextField     txtEmail;

    /** Ô nhập mật khẩu (hiển thị dấu chấm thay vì ký tự). */
    @FXML private PasswordField txtPassword;

    /** Ô xác nhận mật khẩu — phải khớp với txtPassword. */
    @FXML private PasswordField txtConfirm;

    /**
     * Dropdown chọn vai trò: "Bidder" hoặc "Seller".
     * Admin không đăng ký qua form — được tạo bởi DatabaseManager.seedDefaultAdmin().
     */
    @FXML private ComboBox<String> cmbRole;

    /** Nhãn hiển thị thông báo lỗi validation. Mặc định ẩn. */
    @FXML private Label         lblError;

    /** Nút đăng ký — bị disable khi đang xử lý để tránh double-submit. */
    @FXML private Button        btnRegister;

    // ─── Services ────────────────────────────────────────────────────────

    /** AuthService — thực hiện đăng ký qua ServerClient (NETWORK) hoặc trực tiếp (LOCAL). */
    private final AuthService authService = AuthService.getInstance();

    /**
     * Khởi tạo controller — được JavaFX gọi sau khi inject tất cả @FXML fields.
     * Điền options cho dropdown role, ẩn nhãn lỗi ban đầu.
     */
    @FXML
    public void initialize() {
        if (cmbRole != null) {
            cmbRole.getItems().addAll("Bidder", "Seller"); // Chỉ 2 role user có thể đăng ký
            cmbRole.getSelectionModel().selectFirst();     // Chọn "Bidder" mặc định
        }
        if (lblError != null) {
            lblError.setVisible(false);  // Ẩn hiển thị
            lblError.setManaged(false);  // Không chiếm không gian layout
        }
    }

    /**
     * Xử lý sự kiện nhấn nút "Tạo tài khoản".
     *
     * <p><b>Luồng:</b>
     * <ol>
     *   <li>validate() — kiểm tra tất cả fields</li>
     *   <li>Lấy giá trị từ các FXML fields</li>
     *   <li>Tạo Task chạy authService.register() trên background thread</li>
     *   <li>Thành công → goToLogin()</li>
     *   <li>Thất bại → showError() (username đã tồn tại, DB lỗi...)</li>
     * </ol>
     * </p>
     */
    @FXML
    private void onRegister() {
        if (!validate()) return; // Validation thất bại → dừng, không submit

        // Lấy giá trị an toàn (null check phòng khi FXML thiếu component)
        String fullName  = txtFullName  != null ? txtFullName.getText().trim()  : "";
        String username  = txtUsername  != null ? txtUsername.getText().trim()   : "";
        String email     = txtEmail     != null ? txtEmail.getText().trim()      : "";
        String password  = txtPassword  != null ? txtPassword.getText()          : "";
        String roleStr   = cmbRole      != null ? cmbRole.getValue()             : "Bidder";

        // Chuyển đổi String role sang UserRole enum
        // "Seller" → UserRole.SELLER, mọi giá trị khác → UserRole.BIDDER (mặc định)
        UserRole role = "Seller".equals(roleStr) ? UserRole.SELLER : UserRole.BIDDER;

        setLoading(true); // Disable nút, hiển thị "Đang xử lý..."

        // Task: chạy đăng ký trên background thread (tránh block UI)
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                // Tách họ và tên từ fullName
                // split(" ", 2): tối đa 2 phần — từ đầu và phần còn lại
                // Ví dụ: "Nguyễn Văn An" → ["Nguyễn", "Văn An"]
                String[] nameParts = fullName.split(" ", 2);
                String firstName = nameParts[0];                              // Họ: "Nguyễn"
                String lastName  = nameParts.length > 1 ? nameParts[1] : ""; // Tên: "Văn An"

                // Gọi AuthService.register() — throw nếu username đã tồn tại
                authService.register(firstName, lastName, email, username, password, role, "", "");
                // 2 tham số rỗng cuối: phone, city — chưa dùng, để dành mở rộng
                return null; // Task<Void> phải return null
            }
        };

        // Callback thành công: quay về Login
        task.setOnSucceeded(e -> {
            setLoading(false);
            Platform.runLater(this::goToLogin); // Chạy UI update trên JavaFX thread
        });

        // Callback thất bại: hiển thị lỗi
        task.setOnFailed(e -> {
            setLoading(false);
            showError(task.getException().getMessage()); // Ví dụ: "Tên đăng nhập đã tồn tại"
        });

        new Thread(task, "register-thread").start(); // Chạy task trên thread mới
    }

    /**
     * Xử lý sự kiện nhấn "Quay lại đăng nhập".
     */
    @FXML
    private void onBackToLogin() {
        goToLogin(); // Điều hướng về Login.fxml
    }

    /**
     * Validate toàn bộ form theo thứ tự — fail-fast (dừng khi tìm thấy lỗi đầu tiên).
     *
     * <p>Kiểm tra theo thứ tự từ trên xuống: fullName → username → email → password → confirm.
     * Hiển thị lỗi của field đầu tiên không hợp lệ.</p>
     *
     * @return true nếu tất cả fields hợp lệ, false nếu có bất kỳ lỗi nào
     */
    private boolean validate() {
        hideError(); // Xóa lỗi cũ trước khi validate lại

        // Kiểm tra từng field — return false ngay khi tìm thấy lỗi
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
        // Kiểm tra xác nhận mật khẩu khớp
        if (txtConfirm != null && !txtConfirm.getText().equals(txtPassword.getText())) {
            showError("Mật khẩu xác nhận không khớp"); return false;
        }
        return true; // Tất cả fields hợp lệ
    }

    /**
     * Điều hướng về màn hình Login.fxml — dùng chung cho cả đăng ký thành công và "Quay lại".
     */
    private void goToLogin() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Login.fxml"));
            Stage stage = getStage();
            if (stage != null) stage.setScene(new Scene(root, 900, 620)); // Giữ kích thước
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Hiển thị thông báo lỗi trên lblError.
     * {@code Platform.runLater()} để thread-safe (có thể gọi từ background thread).
     *
     * @param msg Nội dung thông báo lỗi
     */
    private void showError(String msg) {
        Platform.runLater(() -> {
            if (lblError != null) {
                lblError.setText(msg != null ? msg : "Đã xảy ra lỗi");
                lblError.setVisible(true);
                lblError.setManaged(true);
            }
        });
    }

    /** Ẩn nhãn lỗi. */
    private void hideError() {
        if (lblError != null) {
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    /**
     * Bật/tắt loading state — disable nút đăng ký khi đang xử lý.
     *
     * @param on true = đang loading, false = đã xong
     */
    private void setLoading(boolean on) {
        Platform.runLater(() -> {
            if (btnRegister != null) {
                btnRegister.setDisable(on); // Disable để tránh gửi nhiều lần
                btnRegister.setText(on ? "Đang xử lý..." : "Tạo tài khoản");
            }
        });
    }

    /**
     * Lấy Stage hiện tại từ bất kỳ node FXML nào.
     *
     * @return Stage hiện tại, hoặc null nếu không tìm thấy
     */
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
