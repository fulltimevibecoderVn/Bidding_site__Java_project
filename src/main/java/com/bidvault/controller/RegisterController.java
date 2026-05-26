package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.UserRole;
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
 * Controller cho màn hình đăng ký tài khoản mới (Register.fxml).
 * Xử lý xác thực dữ liệu đầu vào và gọi {@link AuthService} để tạo tài khoản.
 */
public class RegisterController {

    /** Trường nhập họ tên đầy đủ. */
    @FXML private TextField     txtFullName;

    /** Trường nhập tên đăng nhập. */
    @FXML private TextField     txtUsername;

    /** Trường nhập địa chỉ email. */
    @FXML private TextField     txtEmail;

    /** Trường nhập mật khẩu. */
    @FXML private PasswordField txtPassword;

    /** Trường nhập xác nhận mật khẩu. */
    @FXML private PasswordField txtConfirm;

    /** Hộp chọn vai trò người dùng (Bidder hoặc Seller). */
    @FXML private ComboBox<String> cmbRole;

    /** Nhãn hiển thị thông báo lỗi. */
    @FXML private Label         lblError;

    /** Nút thực hiện đăng ký. */
    @FXML private Button        btnRegister;

    /** Dịch vụ xác thực và đăng ký tài khoản. */
    private final AuthService authService = AuthService.getInstance();

    /**
     * Khởi tạo controller sau khi FXML được nạp.
     * Điền danh sách vai trò và ẩn nhãn lỗi mặc định.
     */
    @FXML
    public void initialize() {
        if (cmbRole != null) {
            cmbRole.getItems().addAll("Bidder", "Seller");
            cmbRole.getSelectionModel().selectFirst();
        }
        if (lblError != null) { lblError.setVisible(false); lblError.setManaged(false); }
    }

    /**
     * Xử lý sự kiện nhấn nút đăng ký.
     * Xác thực dữ liệu đầu vào, sau đó gọi API đăng ký trên background thread.
     */
    @FXML
    private void onRegister() {
        if (!validate()) return;

        String fullName  = txtFullName  != null ? txtFullName.getText().trim()  : "";
        String username  = txtUsername  != null ? txtUsername.getText().trim()   : "";
        String email     = txtEmail     != null ? txtEmail.getText().trim()      : "";
        String password  = txtPassword  != null ? txtPassword.getText()          : "";
        String roleStr   = cmbRole      != null ? cmbRole.getValue()             : "Bidder";
        UserRole role    = "Seller".equals(roleStr) ? UserRole.SELLER : UserRole.BIDDER;

        setLoading(true);

        Task<Void> task = new Task<>() {
            @Override protected Void call() throws Exception {
                // Tách họ và tên từ chuỗi họ tên đầy đủ
                String[] nameParts = fullName.split(" ", 2);
                String firstName = nameParts[0];
                String lastName = nameParts.length > 1 ? nameParts[1] : "";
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

    /**
     * Xử lý sự kiện nhấn nút quay lại màn hình đăng nhập.
     */
    @FXML
    private void onBackToLogin() { goToLogin(); }

    /**
     * Xác thực dữ liệu đầu vào của form đăng ký.
     *
     * @return {@code true} nếu tất cả các trường hợp lệ, {@code false} nếu có lỗi
     */
    private boolean validate() {
        hideError();
        if (txtFullName != null && txtFullName.getText().isBlank()) { showError("Vui lòng nhập họ tên"); return false; }
        if (txtUsername != null && txtUsername.getText().isBlank())  { showError("Vui lòng nhập username"); return false; }
        if (txtEmail    != null && txtEmail.getText().isBlank())     { showError("Vui lòng nhập email"); return false; }
        if (txtPassword != null && txtPassword.getText().isBlank())  { showError("Vui lòng nhập mật khẩu"); return false; }
        if (txtConfirm  != null && !txtConfirm.getText().equals(txtPassword.getText())) {
            showError("Mật khẩu xác nhận không khớp"); return false;
        }
        return true;
    }

    /**
     * Điều hướng về màn hình đăng nhập.
     */
    private void goToLogin() {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Login.fxml"));
            Stage stage = getStage();
            if (stage != null) stage.setScene(new Scene(root, 900, 620));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /**
     * Hiển thị thông báo lỗi trên nhãn lỗi.
     *
     * @param msg nội dung thông báo lỗi; nếu {@code null} sẽ hiển thị "Đã xảy ra lỗi"
     */
    private void showError(String msg) {
        Platform.runLater(() -> {
            if (lblError != null) {
                lblError.setText(msg != null ? msg : "Đã xảy ra lỗi");
                lblError.setVisible(true); lblError.setManaged(true);
            }
        });
    }

    /**
     * Ẩn nhãn thông báo lỗi.
     */
    private void hideError() {
        if (lblError != null) { lblError.setVisible(false); lblError.setManaged(false); }
    }

    /**
     * Chuyển đổi trạng thái đang tải của form đăng ký.
     * Khi đang tải, nút đăng ký bị vô hiệu hóa.
     *
     * @param on {@code true} để bật trạng thái tải, {@code false} để tắt
     */
    private void setLoading(boolean on) {
        Platform.runLater(() -> {
            if (btnRegister != null) { btnRegister.setDisable(on); btnRegister.setText(on ? "Đang xử lý..." : "Tạo tài khoản"); }
        });
    }

    /**
     * Lấy tham chiếu đến cửa sổ hiện tại thông qua bất kỳ node FXML nào có sẵn.
     *
     * @return đối tượng {@link Stage} hiện tại, hoặc {@code null} nếu không tìm thấy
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
