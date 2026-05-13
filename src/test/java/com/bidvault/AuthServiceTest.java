package com.bidvault;

import com.bidvault.DATA.UserRepository;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests cho AuthService — đăng nhập và đăng ký.
 *
 * Dùng DB test riêng trong thư mục temp để không ảnh hưởng data thật.
 */
class AuthServiceTest {

    @BeforeEach
    void setUp() {
        // Dùng DB in-memory cho test
        System.setProperty("bidvault.db.path", ":memory:");
    }

    // ═══════════════════════════════════════════
    //  Đăng ký
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Đăng ký tài khoản mới thành công")
    void registerNewUserSuccess() {
        assertDoesNotThrow(() ->
                AuthService.getInstance().register(
                        "Nguyen", "Van A", "a@test.com",
                        "testuser_" + System.currentTimeMillis(),
                        "password123", UserRole.BIDDER, "0123456789", "Hanoi"
                )
        );
    }

    @Test
    @DisplayName("Đăng ký username trùng ném RuntimeException")
    void registerDuplicateUsernameThrows() {
        String username = "duplicate_" + System.currentTimeMillis();

        // Đăng ký lần 1 — thành công
        assertDoesNotThrow(() ->
                AuthService.getInstance().register(
                        "Nguyen", "Van B", "b@test.com",
                        username, "pass123", UserRole.BIDDER, "", ""
                )
        );

        // Đăng ký lần 2 — trùng username
        RuntimeException ex = assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().register(
                        "Tran", "Thi C", "c@test.com",
                        username, "pass456", UserRole.SELLER, "", ""
                )
        );
        assertTrue(ex.getMessage().contains("tồn tại") || ex.getMessage().contains("exist"),
                "Thông báo lỗi phải đề cập username đã tồn tại");
    }

    // ═══════════════════════════════════════════
    //  Đăng nhập
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Đăng nhập đúng thông tin trả về User")
    void loginWithCorrectCredentials() {
        String username = "login_test_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();

        assertDoesNotThrow(() ->
                svc.register("Le", "Van D", "d@test.com",
                        username, "mypassword", UserRole.BIDDER, "", "")
        );

        User user = assertDoesNotThrow(() ->
                svc.login(username, "mypassword", UserRole.BIDDER)
        );

        assertNotNull(user);
        assertEquals(username, user.getUsername());
        assertEquals(UserRole.BIDDER, user.getRole());
    }

    @Test
    @DisplayName("Đăng nhập sai mật khẩu ném RuntimeException")
    void loginWithWrongPasswordThrows() {
        String username = "wrongpass_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();

        assertDoesNotThrow(() ->
                svc.register("Pham", "Thi E", "e@test.com",
                        username, "correctpass", UserRole.BIDDER, "", "")
        );

        assertThrows(RuntimeException.class, () ->
                svc.login(username, "wrongpassword", UserRole.BIDDER)
        );
    }

    @Test
    @DisplayName("Đăng nhập sai role ném RuntimeException")
    void loginWithWrongRoleThrows() {
        String username = "wrongrole_" + System.currentTimeMillis();
        AuthService svc = AuthService.getInstance();

        assertDoesNotThrow(() ->
                svc.register("Vo", "Van F", "f@test.com",
                        username, "pass123", UserRole.BIDDER, "", "")
        );

        // Đăng ký là BIDDER nhưng đăng nhập với SELLER
        assertThrows(RuntimeException.class, () ->
                svc.login(username, "pass123", UserRole.SELLER)
        );
    }

    @Test
    @DisplayName("Đăng nhập tài khoản không tồn tại ném RuntimeException")
    void loginNonExistentUserThrows() {
        assertThrows(RuntimeException.class, () ->
                AuthService.getInstance().login("nonexistent_xyz", "anypass", UserRole.BIDDER)
        );
    }
}
