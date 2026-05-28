package com.bidvault;

import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests cho UserRepository — CRUD người dùng.
 * Tất cả đều là integration tests, tự skip nếu không có DB.
 */
@Tag("integration")
class UserRepositoryTest {

    private static UserRepository repo;

    private static boolean isDbAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; }
    }

    @BeforeAll
    static void setUpAll() {
        assumeTrue(isDbAvailable(), "DB không available — bỏ qua UserRepositoryTest");
        repo = new UserRepository();
    }

    @BeforeEach
    void checkDb() {
        assumeTrue(isDbAvailable(), "DB không available");
    }

    // ── Helpers ──────────────────────────────────────────────────

    private String uniqueUsername() {
        return "user_test_" + System.currentTimeMillis();
    }

    private User createTestUser(String username) {
        return repo.register(username, "password123", username + "@test.com",
                "Test User", UserRole.BIDDER);
    }

    // ── register / login ─────────────────────────────────────────

    @Test @DisplayName("register() tạo user mới thành công")
    void registerCreatesUser() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u, "register() phải trả về User mới");
        assertEquals(un, u.getUsername());
    }

    @Test @DisplayName("register() trùng username → trả null")
    void registerDuplicateReturnsNull() {
        String un = uniqueUsername();
        createTestUser(un);
        User dup = createTestUser(un);
        assertNull(dup, "Đăng ký username trùng phải trả null");
    }

    @Test @DisplayName("login() đúng thông tin → trả User")
    void loginCorrectReturnsUser() {
        String un = uniqueUsername();
        createTestUser(un);
        User u = repo.login(un, "password123");
        assertNotNull(u);
        assertEquals(un, u.getUsername());
    }

    @Test @DisplayName("login() sai password → trả null")
    void loginWrongPasswordReturnsNull() {
        String un = uniqueUsername();
        createTestUser(un);
        User u = repo.login(un, "wrongpassword");
        assertNull(u);
    }

    @Test @DisplayName("login() user không tồn tại → trả null")
    void loginUnknownUserReturnsNull() {
        User u = repo.login("nobody_xyz_" + System.currentTimeMillis(), "any");
        assertNull(u);
    }

    // ── findByUsername / findById ─────────────────────────────────

    @Test @DisplayName("findByUsername() tìm đúng user")
    void findByUsernameCorrect() {
        String un = uniqueUsername();
        User created = createTestUser(un);
        assertNotNull(created);
        User found = repo.findByUsername(un);
        assertNotNull(found);
        assertEquals(un, found.getUsername());
    }

    @Test @DisplayName("findById() tìm đúng user theo id")
    void findByIdCorrect() {
        String un = uniqueUsername();
        User created = createTestUser(un);
        assertNotNull(created);
        User found = repo.findById(created.getId());
        assertNotNull(found);
        assertEquals(un, found.getUsername());
    }

    @Test @DisplayName("findById() id không tồn tại → null")
    void findByIdMissingReturnsNull() {
        assertNull(repo.findById("nonexistent-id-xyz-123"));
    }

    // ── updateProfile ─────────────────────────────────────────────

    @Test @DisplayName("updateProfile() cập nhật fullName và email thành công")
    void updateProfileSuccess() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        boolean ok = repo.updateProfile(u.getId(), "Nguyễn Văn Test", "newemail@test.com");
        assertTrue(ok, "updateProfile() phải trả true");

        User updated = repo.findById(u.getId());
        assertNotNull(updated);
        assertEquals("Nguyễn Văn Test", updated.getFullName());
        assertEquals("newemail@test.com", updated.getEmail());
    }

    @Test @DisplayName("updateProfile() id không tồn tại → false")
    void updateProfileMissingIdReturnsFalse() {
        boolean ok = repo.updateProfile("nonexistent-id-xyz", "New Name", "new@email.com");
        assertFalse(ok);
    }

    // ── changePassword ────────────────────────────────────────────

    @Test @DisplayName("changePassword() đúng mật khẩu cũ → thành công")
    void changePasswordSuccess() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        boolean ok = repo.changePassword(u.getId(), "password123", "newpassword456");
        assertTrue(ok, "changePassword() phải trả true khi mật khẩu cũ đúng");

        // Verify: login bằng mật khẩu mới được
        User logged = repo.login(un, "newpassword456");
        assertNotNull(logged, "Đăng nhập bằng mật khẩu mới phải thành công");

        // Verify: login bằng mật khẩu cũ không được
        User old = repo.login(un, "password123");
        assertNull(old, "Đăng nhập bằng mật khẩu cũ phải thất bại");
    }

    @Test @DisplayName("changePassword() sai mật khẩu cũ → false")
    void changePasswordWrongOldPasswordReturnsFalse() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        boolean ok = repo.changePassword(u.getId(), "wrongoldpass", "newpassword456");
        assertFalse(ok, "changePassword() phải trả false khi mật khẩu cũ sai");

        // Verify: mật khẩu gốc vẫn hoạt động
        User logged = repo.login(un, "password123");
        assertNotNull(logged, "Mật khẩu gốc vẫn phải hoạt động sau khi đổi thất bại");
    }

    // ── setBanned / changeRole ────────────────────────────────────

    @Test @DisplayName("setBanned(true) → user bị khóa")
    void setBannedTrue() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        boolean ok = repo.setBanned(u.getId(), true);
        assertTrue(ok);

        User found = repo.findById(u.getId());
        assertNotNull(found);
        assertTrue(found.isBanned(), "User phải bị khóa sau setBanned(true)");
    }

    @Test @DisplayName("setBanned(false) → user được mở khóa")
    void setBannedFalse() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        repo.setBanned(u.getId(), true);
        repo.setBanned(u.getId(), false);

        User found = repo.findById(u.getId());
        assertNotNull(found);
        assertFalse(found.isBanned(), "User phải được mở khóa sau setBanned(false)");
    }

    @Test @DisplayName("changeRole() BIDDER → SELLER lưu vào DB")
    void changeRoleBidderToSeller() {
        String un = uniqueUsername();
        User u = repo.register(un, "pass", un + "@test.com", "Test", UserRole.BIDDER);
        assertNotNull(u);
        assertEquals(UserRole.BIDDER, u.getRole());

        boolean ok = repo.changeRole(u.getId(), UserRole.SELLER);
        assertTrue(ok, "changeRole() phải thành công");

        User updated = repo.findById(u.getId());
        assertNotNull(updated);
        assertEquals(UserRole.SELLER, updated.getRole(),
                "Role phải được cập nhật thành SELLER trong DB");
    }

    // ── deleteById ────────────────────────────────────────────────

    @Test @DisplayName("deleteById() xóa user thành công")
    void deleteByIdSuccess() {
        String un = uniqueUsername();
        User u = createTestUser(un);
        assertNotNull(u);

        boolean ok = repo.deleteById(u.getId());
        assertTrue(ok);

        User found = repo.findById(u.getId());
        assertNull(found, "User phải không tìm được sau khi xóa");
    }

    @Test @DisplayName("existsByUsername() đúng sau register và delete")
    void existsByUsernameLifecycle() {
        String un = uniqueUsername();
        assertFalse(repo.existsByUsername(un), "Chưa tạo → không tồn tại");

        User u = createTestUser(un);
        assertNotNull(u);
        assertTrue(repo.existsByUsername(un), "Sau register → phải tồn tại");

        repo.deleteById(u.getId());
        assertFalse(repo.existsByUsername(un), "Sau delete → không tồn tại");
    }
}