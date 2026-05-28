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
 * Integration tests — cần MySQL đang chạy.
 * Nếu không có MySQL, tất cả test tự động SKIP (không fail đỏ).
 */
@Tag("integration")
class AuthServiceTest {

    private static boolean isMysqlAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; }
    }

    @BeforeEach
    void setUp() {
        assumeTrue(isMysqlAvailable(), "MySQL không available — bỏ qua integration tests");
    }

    @Test @DisplayName("Đăng ký tài khoản mới thành công")
    void registerNewUserSuccess() {
        assertDoesNotThrow(() ->
                AuthService.getInstance().register(
                        "Nguyen", "Van A", "a@test.com",
                        "testuser_" + System.currentTimeMillis(),
                        "password123", UserRole.BIDDER, "", "")
        );
    }

    @Test @DisplayName("Đăng ký username trùng ném RuntimeException")
    void registerDuplicateUsernameThrows() {
        String username = "dup_" + System.currentTimeMillis();
        assertDoesNotThrow(() ->
                AuthService.getInstance().register("A", "B", "b@test.com", username, "pass", UserRole.BIDDER, "", "")
        );
        assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().register("C", "D", "d@test.com", username, "pass2", UserRole.SELLER, "", "")
        );
    }

    @Test @DisplayName("Đăng nhập đúng thông tin trả về User")
    void loginWithCorrectCredentials() {
        String username = "login_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();
        assertDoesNotThrow(() ->
                svc.register("Le", "Van D", "d@test.com", username, "mypassword", UserRole.BIDDER, "", "")
        );
        User user = assertDoesNotThrow(() -> svc.login(username, "mypassword", UserRole.BIDDER));
        assertNotNull(user);
        assertEquals(username, user.getUsername());
    }

    @Test @DisplayName("Đăng nhập sai mật khẩu ném RuntimeException")
    void loginWithWrongPasswordThrows() {
        String username = "wrongpass_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();
        assertDoesNotThrow(() ->
                svc.register("P", "Q", "q@test.com", username, "correctpass", UserRole.BIDDER, "", "")
        );
        assertThrows(RuntimeException.class, () -> svc.login(username, "wrongpassword", UserRole.BIDDER));
    }

    @Test @DisplayName("Đăng nhập tài khoản không tồn tại ném RuntimeException")
    void loginNonExistentUserThrows() {
        assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().login("nonexistent_xyz_999", "anypass", UserRole.BIDDER)
        );
    }
}