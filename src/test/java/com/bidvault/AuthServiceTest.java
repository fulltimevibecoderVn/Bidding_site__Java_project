package com.bidvault;

import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Integration tests cho {@link AuthService} — đăng ký và đăng nhập tài khoản.
 *
 * <p>Tất cả test đều cần MySQL đang chạy.
 * Nếu không có MySQL, tất cả test tự động <b>SKIP</b> (không fail đỏ CI/CD).</p>
 *
 * <p>Mỗi test dùng username duy nhất (timestamp) để tránh conflict giữa các lần chạy.</p>
 */
@Tag("integration") // Đánh dấu để có thể chạy riêng: mvn test -Dgroups=integration
class AuthServiceTest {

    /**
     * Kiểm tra MySQL có đang chạy bằng cách tạo DatabaseManager.
     * Nếu thất bại → return false → test sẽ được skip.
     *
     * @return {@code true} nếu MySQL available, {@code false} nếu không kết nối được
     */
    private static boolean isMysqlAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; } // Kết nối DB thất bại → không available
    }

    /**
     * Trước mỗi test: bỏ qua nếu MySQL không available.
     * {@code assumeTrue} không fail test — chỉ SKIP (status Assumptions.Failed).
     */
    @BeforeEach
    void setUp() {
        // Skip tất cả test nếu MySQL không chạy — không gây fail CI
        assumeTrue(isMysqlAvailable(), "MySQL không available — bỏ qua integration tests");
    }

    /**
     * Đăng ký tài khoản mới với username unique → phải không ném exception.
     * Dùng timestamp để tạo username duy nhất mỗi lần test.
     */
    @Test @DisplayName("Đăng ký tài khoản mới thành công")
    void registerNewUserSuccess() {
        assertDoesNotThrow(() ->
                AuthService.getInstance().register(
                        "Nguyen",                                       // Tên
                        "Van A",                                        // Họ
                        "a@test.com",                                   // Email
                        "testuser_" + System.currentTimeMillis(),       // Username unique theo timestamp
                        "password123",                                  // Mật khẩu
                        UserRole.BIDDER,                                // Vai trò
                        "", "")                                         // Phone, address (có thể rỗng)
        );
    }

    /**
     * Đăng ký username đã tồn tại → phải ném RuntimeException.
     * Kiểm tra DB constraint unique username được enforce đúng.
     */
    @Test @DisplayName("Đăng ký username trùng ném RuntimeException")
    void registerDuplicateUsernameThrows() {
        // Tạo username unique cho test này
        String username = "dup_" + System.currentTimeMillis();
        // Lần đầu đăng ký → thành công
        assertDoesNotThrow(() ->
                AuthService.getInstance().register("A", "B", "b@test.com", username, "pass", UserRole.BIDDER, "", "")
        );
        // Lần hai đăng ký cùng username → phải ném RuntimeException (unique violation)
        assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().register("C", "D", "d@test.com", username, "pass2", UserRole.SELLER, "", "")
        );
    }

    /**
     * Đăng nhập với username và password đúng → phải trả về User hợp lệ.
     * Luồng: đăng ký trước → đăng nhập với thông tin vừa đăng ký.
     */
    @Test @DisplayName("Đăng nhập đúng thông tin trả về User")
    void loginWithCorrectCredentials() {
        // Tạo username và lấy AuthService instance
        String username = "login_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();
        // Đăng ký tài khoản mới trước
        assertDoesNotThrow(() ->
                svc.register("Le", "Van D", "d@test.com", username, "mypassword", UserRole.BIDDER, "", "")
        );
        // Đăng nhập với thông tin đúng → phải trả về User
        User user = assertDoesNotThrow(() -> svc.login(username, "mypassword", UserRole.BIDDER));
        assertNotNull(user);                        // User không được null
        assertEquals(username, user.getUsername()); // Username phải khớp
    }

    /**
     * Đăng nhập với password sai → phải ném RuntimeException.
     * Đảm bảo không cho đăng nhập khi mật khẩu không khớp.
     */
    @Test @DisplayName("Đăng nhập sai mật khẩu ném RuntimeException")
    void loginWithWrongPasswordThrows() {
        // Tạo tài khoản trước
        String username = "wrongpass_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();
        // Đăng ký với password "correctpass"
        assertDoesNotThrow(() ->
                svc.register("P", "Q", "q@test.com", username, "correctpass", UserRole.BIDDER, "", "")
        );
        // Đăng nhập với "wrongpassword" sai → phải ném RuntimeException
        assertThrows(RuntimeException.class, () -> svc.login(username, "wrongpassword", UserRole.BIDDER));
    }

    /**
     * Đăng nhập với username không tồn tại trong DB → phải ném RuntimeException.
     * Không được trả null — phải báo lỗi rõ ràng.
     */
    @Test @DisplayName("Đăng nhập tài khoản không tồn tại ném RuntimeException")
    void loginNonExistentUserThrows() {
        // Username "nonexistent_xyz_999" không tồn tại trong DB
        assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().login("nonexistent_xyz_999", "anypass", UserRole.BIDDER)
        );
    }
}
