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

/**
 * Controller cho màn hình đăng nhập (Login.fxml).
 *
 * <p><b>Vai trò:</b> Xử lý toàn bộ logic đăng nhập:
 * validate input → gửi request qua ServerClient → điều hướng sang MainShell.</p>
 *
 * <p><b>JavaFX MVC:</b>
 * <ul>
 *   <li>View: Login.fxml (FXML định nghĩa layout và component ID)</li>
 *   <li>Controller: LoginController.java (xử lý sự kiện, cập nhật UI)</li>
 *   <li>Model: User object từ ServerClient.login()</li>
 * </ul>
 * </p>
 *
 * <p><b>Background Thread Pattern (JavaFX Task):</b>
 * Login phải chạy trên background thread (không phải UI thread) vì:
 * <ul>
 *   <li>sendRequest() là blocking I/O — chờ server trả Response</li>
 *   <li>Nếu chạy trên UI thread → UI bị đóng băng trong khi chờ</li>
 * </ul>
 * Dùng {@link Task} để chạy công việc nặng trên background, update UI trên JavaFX thread.</p>
 *
 * <p><b>Role-based login:</b> Thử lần lượt BIDDER → SELLER → ADMIN.
 * Server trả User với đúng role từ DB — không cần user chọn role.</p>
 */
public class LoginController {

    // ─── FXML fields — được JavaFX tự inject khi load FXML ─────────────

    /**
     * Ô nhập tên đăng nhập.
     * {@code @FXML}: JavaFX inject giá trị này từ FXML (fx:id="txtUsername").
     */
    @FXML private TextField     txtUsername;

    /**
     * Ô nhập mật khẩu (ẩn ký tự bằng dấu chấm).
     * PasswordField khác TextField ở chỗ: không hiển thị plain text.
     */
    @FXML private PasswordField txtPassword;

    /**
     * Nhãn hiển thị thông báo lỗi (ví dụ: "Sai mật khẩu").
     * Mặc định ẩn (visible=false) — chỉ hiện khi có lỗi.
     */
    @FXML private Label         lblError;

    /**
     * Nút đăng nhập — bị disable khi đang loading (tránh double-click).
     */
    @FXML private Button        btnLogin;

    // ─── Services ───────────────────────────────────────────────────────

    /**
     * AuthService — dùng cho LOCAL mode (khi ServerClient không kết nối được server).
     * Trong NETWORK mode, đăng nhập qua ServerClient.login() thay vì gọi trực tiếp.
     */
    private final AuthService authService = AuthService.getInstance();

    /**
     * Phương thức khởi tạo — JavaFX gọi tự động sau khi inject tất cả @FXML fields.
     *
     * <p><b>Thứ tự gọi:</b> Constructor → @FXML inject → initialize().</p>
     *
     * <p><b>Nếu @FXML fields null:</b> Kiểm tra null trước khi dùng để tránh NullPointerException
     * khi FXML không có component đó (ví dụ: test environment, FXML thiếu fx:id).</p>
     */
    @FXML
    public void initialize() {
        // Enter trên ô password → tự động đăng nhập (UX cải thiện)
        if (txtPassword != null) txtPassword.setOnAction(e -> onLogin());

        // Enter trên ô username → chuyển focus sang ô password
        if (txtUsername != null) txtUsername.setOnAction(e -> {
            if (txtPassword != null) txtPassword.requestFocus(); // Focus chuyển sang password
        });

        // Ẩn label lỗi ban đầu (không chiếm chỗ trong layout)
        // setVisible(false): ẩn về mặt hiển thị
        // setManaged(false): ẩn về mặt layout (không chiếm không gian)
        if (lblError != null) {
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    /**
     * Xử lý sự kiện nhấn nút "Đăng nhập" (onAction trong FXML).
     *
     * <p><b>Luồng xử lý:</b>
     * <ol>
     *   <li>Validate input (username, password không rỗng)</li>
     *   <li>Hiển thị loading state (disable nút, thay text)</li>
     *   <li>Tạo Task chạy login trên background thread</li>
     *   <li>Thử từng role: BIDDER → SELLER → ADMIN (gọi ServerClient.login())</li>
     *   <li>Thành công → navigateToShell(user)</li>
     *   <li>Thất bại → showError(message)</li>
     * </ol>
     * </p>
     *
     * <p><b>Tại sao thử nhiều role?</b>
     * User không chọn role khi đăng nhập. Server trả đúng role từ DB.
     * Thử BIDDER trước (phổ biến nhất) để tối ưu số lần request.</p>
     */
    @FXML
    private void onLogin() {
        if (txtUsername == null || txtPassword == null) return; // Guard nếu FXML lỗi

        String username = txtUsername.getText().trim(); // Loại bỏ khoảng trắng đầu/cuối
        String password = txtPassword.getText();         // Mật khẩu giữ nguyên (không trim)

        // Validate input
        if (username.isBlank()) { showError("Vui lòng nhập tên đăng nhập"); return; }
        if (password.isBlank()) { showError("Vui lòng nhập mật khẩu"); return; }

        hideError();       // Ẩn lỗi cũ (nếu có)
        setLoading(true);  // Disable form, hiển thị "Đang xác thực..."

        // Task: chạy công việc nặng trên background thread (không block UI thread)
        Task<User> task = new Task<>() {
            @Override
            protected User call() throws Exception {
                // Thử từng role — server trả đúng role nếu login thành công
                for (UserRole role : new UserRole[]{UserRole.BIDDER, UserRole.SELLER, UserRole.ADMIN}) {
                    Response res = ServerClient.getInstance().login(username, password, role);
                    // Kiểm tra thành công VÀ data là User object
                    if (res.isSuccess() && res.getData() instanceof User u) return u;
                }
                // Nếu không role nào thành công → throw để task.setOnFailed() xử lý
                throw new RuntimeException("Sai tên đăng nhập hoặc mật khẩu");
            }
        };

        // Callback khi Task thành công — chạy trên JavaFX Application Thread
        task.setOnSucceeded(e -> {
            setLoading(false);              // Restore form
            navigateToShell(task.getValue()); // Điều hướng với User object vừa login
        });

        // Callback khi Task thất bại — chạy trên JavaFX Application Thread
        task.setOnFailed(e -> {
            setLoading(false);
            showError(task.getException().getMessage()); // Hiển thị lý do lỗi
        });

        // Khởi động background thread chạy task
        new Thread(task, "login-thread").start();
    }

    /**
     * Xử lý sự kiện nhấn "Chưa có tài khoản? Đăng ký" — chuyển sang Register.fxml.
     */
    @FXML
    private void onRegister() {
        try {
            // Load Register.fxml và thay thế scene hiện tại
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/Register.fxml"));
            Stage stage = getStage();
            if (stage != null) {
                stage.setScene(new Scene(root, 900, 620)); // Giữ nguyên kích thước cửa sổ
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Điều hướng đến MainShell sau khi đăng nhập thành công.
     *
     * <p>{@code Platform.runLater()}: Đảm bảo thao tác UI (thay đổi scene) chạy
     * trên JavaFX Application Thread — không được thay đổi UI từ background thread.</p>
     *
     * <p>Sau khi load MainShell.fxml, gọi setCurrentUser(user) để shell biết
     * ai đang đăng nhập và hiển thị đúng menu/nội dung.</p>
     *
     * @param user User object đã xác thực từ server
     */
    private void navigateToShell(User user) {
        Platform.runLater(() -> { // Chạy trên UI thread
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainShell.fxml"));
                Parent root = loader.load();

                // Lấy controller của MainShell và truyền User vào
                MainShellController ctrl = loader.getController();
                ctrl.setCurrentUser(user); // Shell cần biết user để hiển thị đúng nội dung

                Stage stage = getStage();
                if (stage != null) {
                    stage.setScene(new Scene(root, 1100, 700)); // Shell rộng hơn Login
                    stage.setMinWidth(900);
                    stage.setMinHeight(600);
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                showError("Không thể mở dashboard");
            }
        });
    }

    /**
     * Lấy Stage hiện tại từ bất kỳ node FXML nào.
     *
     * <p>JavaFX: Node → Scene → Window (Stage).
     * Thử nhiều node để tăng khả năng tìm thấy stage (phòng khi 1 node bị null).</p>
     *
     * @return Stage hiện tại, hoặc null nếu không tìm thấy
     */
    private Stage getStage() {
        // Thử từng node — node nào có scene thì lấy stage từ đó
        if (btnLogin  != null && btnLogin.getScene()   != null) return (Stage) btnLogin.getScene().getWindow();
        if (txtUsername != null && txtUsername.getScene() != null) return (Stage) txtUsername.getScene().getWindow();
        if (txtPassword != null && txtPassword.getScene() != null) return (Stage) txtPassword.getScene().getWindow();
        if (lblError  != null && lblError.getScene()   != null) return (Stage) lblError.getScene().getWindow();
        return null; // Không tìm thấy (hiếm gặp)
    }

    /**
     * Hiển thị thông báo lỗi trên lblError.
     *
     * <p>{@code Platform.runLater()} vì có thể được gọi từ background thread (task.setOnFailed).
     * Mọi thao tác UI đều phải chạy trên JavaFX Application Thread.</p>
     *
     * @param msg Nội dung thông báo lỗi — hiển thị trực tiếp cho user
     */
    private void showError(String msg) {
        Platform.runLater(() -> {
            if (lblError != null) {
                lblError.setText(msg != null ? msg : "Đã xảy ra lỗi"); // Fallback nếu msg null
                lblError.setVisible(true);  // Hiện ra
                lblError.setManaged(true);  // Chiếm không gian trong layout
            }
        });
    }

    /**
     * Ẩn nhãn thông báo lỗi (setVisible + setManaged false).
     */
    private void hideError() {
        if (lblError != null) {
            lblError.setVisible(false);  // Ẩn hiển thị
            lblError.setManaged(false);  // Giải phóng không gian layout
        }
    }

    /**
     * Bật/tắt trạng thái loading — vô hiệu hóa form khi đang gửi request.
     *
     * <p>Ngăn user nhấn login nhiều lần trong khi đang chờ server.
     * Thay text nút để user biết đang xử lý.</p>
     *
     * @param on true = đang loading (disable form), false = xong (enable lại)
     */
    private void setLoading(boolean on) {
        Platform.runLater(() -> {
            if (btnLogin != null) {
                btnLogin.setDisable(on); // Disable khi loading, enable lại khi xong
                btnLogin.setText(on ? "Đang xác thực..." : "Đăng nhập"); // Text feedback
            }
            // Disable cả input để user không thể chỉnh trong khi loading
            if (txtUsername != null) txtUsername.setDisable(on);
            if (txtPassword != null) txtPassword.setDisable(on);
        });
    }
}
