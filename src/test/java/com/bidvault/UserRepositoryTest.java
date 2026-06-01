package com.bidvault;

import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Integration tests cho {@link UserRepository} — CRUD người dùng với MySQL.
 *
 * <p>Tất cả test đều cần MySQL đang chạy.
 * Nếu không có MySQL, toàn bộ class tự động <b>SKIP</b> — không fail đỏ CI/CD.</p>
 *
 * <p>Mỗi test dùng username unique (timestamp-based) để tránh conflict khi chạy song song.
 * Helper {@link #createTestUser(String)} để tái sử dụng logic tạo user test.</p>
 */
@Tag("integration") // Tag để lọc khi chạy: mvn test -Dgroups=integration
class UserRepositoryTest {

    /** Instance shared giữa các test trong class — khởi tạo một lần duy nhất. */
    private static UserRepository repo;

    /**
     * Kiểm tra MySQL available bằng cách tạo DatabaseManager.
     *
     * @return {@code true} nếu kết nối MySQL thành công, {@code false} nếu không
     */
    private static boolean isDbAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; } // Exception = không có MySQL
    }

    /**
     * Khởi tạo repository một lần cho cả class — tránh tạo lại mỗi test.
     * Skip toàn bộ class nếu MySQL không available.
     */
    @BeforeAll
    static void setUpAll() {
        // Nếu DB không available → skip tất cả test trong class (không fail)
        assumeTrue(isDbAvailable(), "DB không available — bỏ qua UserRepositoryTest");
        repo = new UserRepository(); // Tạo repository một lần dùng cho tất cả test
    }

    /**
     * Trước mỗi test: kiểm tra DB vẫn available (phòng trường hợp mất kết nối giữa chừng).
     */
    @BeforeEach
    void checkDb() {
        assumeTrue(isDbAvailable(), "DB không available"); // Skip test nếu DB mất kết nối
    }

    // ── Helpers ──────────────────────────────────────────────────

    /**
     * Tạo username duy nhất theo timestamp để tránh conflict.
     * Mỗi lần gọi trả về username khác nhau.
     *
     * @return Username có dạng "user_test_[timestamp]"
     */
    private String uniqueUsername() {
        return "user_test_" + System.currentTimeMillis(); // timestamp đảm bảo unique
    }

    /**
     * Tạo user test với username cho sẵn, mật khẩu cố định, role BIDDER.
     *
     * @param username Tên đăng nhập unique
     * @return User vừa đăng ký hoặc null nếu thất bại
     */
    private User createTestUser(String username) {
        // Đăng ký Bidder mới với password "password123" và email theo username
        return repo.register(username, "password123", username + "@test.com",
                "Test User", UserRole.BIDDER);
    }

    // ── register / login ─────────────────────────────────────────

    /**
     * register() với username mới → phải tạo thành công và trả về User hợp lệ.
     */
    @Test @DisplayName("register() tạo user mới thành công")
    void registerCreatesUser() {
        String un = uniqueUsername(); // Username unique
        User u = createTestUser(un); // Đăng ký user mới
        assertNotNull(u, "register() phải trả về User mới"); // Không được null
        assertEquals(un, u.getUsername()); // Username phải khớp
    }

    /**
     * register() với username đã tồn tại → phải trả về null (không crash, không exception).
     * DB constraint unique username được xử lý gracefully.
     */
    @Test @DisplayName("register() trùng username → trả null")
    void registerDuplicateReturnsNull() {
        String un = uniqueUsername(); // Username unique
        createTestUser(un);           // Đăng ký lần 1 → thành công
        User dup = createTestUser(un); // Đăng ký lần 2 cùng username → phải trả null
        assertNull(dup, "Đăng ký username trùng phải trả null");
    }

    /**
     * login() đúng username và password → phải trả về User hợp lệ.
     */
    @Test @DisplayName("login() đúng thông tin → trả User")
    void loginCorrectReturnsUser() {
        String un = uniqueUsername(); // Tạo username unique
        createTestUser(un);           // Đăng ký user trước
        User u = repo.login(un, "password123"); // Đăng nhập với đúng thông tin
        assertNotNull(u);                        // Phải trả về User hợp lệ
        assertEquals(un, u.getUsername());       // Username phải khớp
    }

    /**
     * login() với password sai → phải trả về null.
     * Không được trả về User khi mật khẩu không đúng.
     */
    @Test @DisplayName("login() sai password → trả null")
    void loginWrongPasswordReturnsNull() {
        String un = uniqueUsername(); // Tạo username unique
        createTestUser(un);           // Đăng ký user trước
        User u = repo.login(un, "wrongpassword"); // Đăng nhập với password sai
        assertNull(u); // Phải trả null (không thể login với password sai)
    }

    /**
     * login() với username không tồn tại → phải trả về null.
     */
    @Test @DisplayName("login() user không tồn tại → trả null")
    void loginUnknownUserReturnsNull() {
        // Username chắc chắn không tồn tại trong DB
        User u = repo.login("nobody_xyz_" + System.currentTimeMillis(), "any");
        assertNull(u); // User không tồn tại → phải trả null
    }

    // ── findByUsername / findById ─────────────────────────────────

    /**
     * findByUsername() phải tìm và trả về đúng user sau khi đăng ký.
     */
    @Test @DisplayName("findByUsername() tìm đúng user")
    void findByUsernameCorrect() {
        String un = uniqueUsername();          // Username unique
        User created = createTestUser(un);     // Đăng ký user
        assertNotNull(created);                // Đảm bảo đăng ký thành công
        User found = repo.findByUsername(un);  // Tìm theo username
        assertNotNull(found);                  // Phải tìm thấy
        assertEquals(un, found.getUsername()); // Username phải khớp
    }

    /**
     * findById() phải tìm và trả về đúng user theo UUID.
     */
    @Test @DisplayName("findById() tìm đúng user theo id")
    void findByIdCorrect() {
        String un = uniqueUsername();              // Username unique
        User created = createTestUser(un);         // Đăng ký user và lấy ID
        assertNotNull(created);                    // Đảm bảo đăng ký thành công
        User found = repo.findById(created.getId()); // Tìm theo UUID
        assertNotNull(found);                       // Phải tìm thấy
        assertEquals(un, found.getUsername());      // Username phải khớp
    }

    /**
     * findById() với ID không tồn tại → phải trả về null.
     */
    @Test @DisplayName("findById() id không tồn tại → null")
    void findByIdMissingReturnsNull() {
        // ID "nonexistent-id-xyz-123" chắc chắn không có trong DB
        assertNull(repo.findById("nonexistent-id-xyz-123"));
    }

    // ── updateProfile ─────────────────────────────────────────────

    /**
     * updateProfile() với ID đúng → cập nhật fullName và email thành công, trả true.
     * Sau khi update, findById() phải trả về dữ liệu mới.
     */
    @Test @DisplayName("updateProfile() cập nhật fullName và email thành công")
    void updateProfileSuccess() {
        String un = uniqueUsername();       // Username unique
        User u = createTestUser(un);        // Đăng ký user
        assertNotNull(u);                   // Đảm bảo đăng ký thành công

        // Cập nhật fullName và email mới
        boolean ok = repo.updateProfile(u.getId(), "Nguyễn Văn Test", "newemail@test.com");
        assertTrue(ok, "updateProfile() phải trả true"); // Phải trả true khi thành công

        // Reload từ DB để xác nhận dữ liệu đã được lưu
        User updated = repo.findById(u.getId());
        assertNotNull(updated);                                       // Phải tìm thấy user
        assertEquals("Nguyễn Văn Test", updated.getFullName());      // fullName phải khớp
        assertEquals("newemail@test.com", updated.getEmail());        // email phải khớp
    }

    /**
     * updateProfile() với ID không tồn tại → phải trả về false.
     * Không được throw exception — chỉ báo lỗi qua return value.
     */
    @Test @DisplayName("updateProfile() id không tồn tại → false")
    void updateProfileMissingIdReturnsFalse() {
        // ID không tồn tại → update không thể thực hiện
        boolean ok = repo.updateProfile("nonexistent-id-xyz", "New Name", "new@email.com");
        assertFalse(ok); // Phải trả false (0 rows affected)
    }

    // ── changePassword ────────────────────────────────────────────

    /**
     * changePassword() với mật khẩu cũ đúng → trả true, login bằng mật khẩu mới được,
     * login bằng mật khẩu cũ không được.
     */
    @Test @DisplayName("changePassword() đúng mật khẩu cũ → thành công")
    void changePasswordSuccess() {
        String un = uniqueUsername();  // Username unique
        User u = createTestUser(un);   // Đăng ký với password "password123"
        assertNotNull(u);              // Đảm bảo đăng ký thành công

        // Đổi mật khẩu từ "password123" sang "newpassword456"
        boolean ok = repo.changePassword(u.getId(), "password123", "newpassword456");
        assertTrue(ok, "changePassword() phải trả true khi mật khẩu cũ đúng");

        // Verify: login bằng mật khẩu mới được
        User logged = repo.login(un, "newpassword456");
        assertNotNull(logged, "Đăng nhập bằng mật khẩu mới phải thành công");

        // Verify: login bằng mật khẩu cũ không được
        User old = repo.login(un, "password123");
        assertNull(old, "Đăng nhập bằng mật khẩu cũ phải thất bại");
    }

    /**
     * changePassword() với mật khẩu cũ sai → phải trả false, mật khẩu gốc không thay đổi.
     */
    @Test @DisplayName("changePassword() sai mật khẩu cũ → false")
    void changePasswordWrongOldPasswordReturnsFalse() {
        String un = uniqueUsername();  // Username unique
        User u = createTestUser(un);   // Đăng ký với password "password123"
        assertNotNull(u);              // Đảm bảo đăng ký thành công

        // Thử đổi mật khẩu với oldPassword "wrongoldpass" sai → phải trả false
        boolean ok = repo.changePassword(u.getId(), "wrongoldpass", "newpassword456");
        assertFalse(ok, "changePassword() phải trả false khi mật khẩu cũ sai");

        // Verify: mật khẩu gốc "password123" vẫn hoạt động (không bị thay đổi)
        User logged = repo.login(un, "password123");
        assertNotNull(logged, "Mật khẩu gốc vẫn phải hoạt động sau khi đổi thất bại");
    }

    // ── setBanned / changeRole ────────────────────────────────────

    /**
     * setBanned(true) → user bị khóa, findById() trả về user có isBanned() = true.
     */
    @Test @DisplayName("setBanned(true) → user bị khóa")
    void setBannedTrue() {
        String un = uniqueUsername(); // Username unique
        User u = createTestUser(un);  // Đăng ký user
        assertNotNull(u);             // Đảm bảo đăng ký thành công

        boolean ok = repo.setBanned(u.getId(), true); // Khóa tài khoản
        assertTrue(ok); // setBanned phải trả true

        User found = repo.findById(u.getId()); // Load lại từ DB
        assertNotNull(found);
        assertTrue(found.isBanned(), "User phải bị khóa sau setBanned(true)"); // Phải là banned
    }

    /**
     * setBanned(true) rồi setBanned(false) → user được mở khóa, isBanned() = false.
     */
    @Test @DisplayName("setBanned(false) → user được mở khóa")
    void setBannedFalse() {
        String un = uniqueUsername(); // Username unique
        User u = createTestUser(un);  // Đăng ký user
        assertNotNull(u);             // Đảm bảo đăng ký thành công

        repo.setBanned(u.getId(), true);  // Khóa trước
        repo.setBanned(u.getId(), false); // Mở khóa

        User found = repo.findById(u.getId()); // Load lại từ DB
        assertNotNull(found);
        assertFalse(found.isBanned(), "User phải được mở khóa sau setBanned(false)"); // Phải là unbanned
    }

    /**
     * changeRole() đổi BIDDER → SELLER và lưu vào DB.
     * findById() sau đó phải trả về user với role SELLER.
     */
    @Test @DisplayName("changeRole() BIDDER → SELLER lưu vào DB")
    void changeRoleBidderToSeller() {
        // Đăng ký user với role BIDDER (không dùng createTestUser vì cần role cụ thể)
        String un = uniqueUsername();
        User u = repo.register(un, "pass", un + "@test.com", "Test", UserRole.BIDDER);
        assertNotNull(u);                                // Đảm bảo đăng ký thành công
        assertEquals(UserRole.BIDDER, u.getRole());     // Role ban đầu phải là BIDDER

        // Đổi role từ BIDDER → SELLER
        boolean ok = repo.changeRole(u.getId(), UserRole.SELLER);
        assertTrue(ok, "changeRole() phải thành công"); // Phải trả true

        // Load lại từ DB để kiểm tra role đã được cập nhật
        User updated = repo.findById(u.getId());
        assertNotNull(updated);
        assertEquals(UserRole.SELLER, updated.getRole(),
                "Role phải được cập nhật thành SELLER trong DB"); // Phải là SELLER
    }

    // ── deleteById ────────────────────────────────────────────────

    /**
     * deleteById() phải xóa user khỏi DB — findById() sau đó trả null.
     */
    @Test @DisplayName("deleteById() xóa user thành công")
    void deleteByIdSuccess() {
        String un = uniqueUsername(); // Username unique
        User u = createTestUser(un);  // Tạo user
        assertNotNull(u);             // Đảm bảo tạo thành công

        boolean ok = repo.deleteById(u.getId()); // Xóa user
        assertTrue(ok); // deleteById phải trả true

        User found = repo.findById(u.getId()); // Tìm lại sau khi xóa
        assertNull(found, "User phải không tìm được sau khi xóa"); // Phải là null
    }

    /**
     * existsByUsername() lifecycle test: false trước register → true sau register → false sau delete.
     * Kiểm tra toàn bộ vòng đời của username trong DB.
     */
    @Test @DisplayName("existsByUsername() đúng sau register và delete")
    void existsByUsernameLifecycle() {
        String un = uniqueUsername();
        // Trước khi tạo: username chưa tồn tại
        assertFalse(repo.existsByUsername(un), "Chưa tạo → không tồn tại");

        // Sau khi đăng ký: username tồn tại
        User u = createTestUser(un);
        assertNotNull(u);
        assertTrue(repo.existsByUsername(un), "Sau register → phải tồn tại");

        // Sau khi xóa: username không còn tồn tại
        repo.deleteById(u.getId());
        assertFalse(repo.existsByUsername(un), "Sau delete → không tồn tại");
    }
}
