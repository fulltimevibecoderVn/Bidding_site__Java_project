package com.bidvault;

import com.bidvault.domain.user.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho User Hierarchy — kiểm tra OOP Inheritance và Polymorphism.
 *
 * <p>Bao gồm:
 * <ul>
 *   <li>Mỗi loại user có role đúng (Bidder/Seller/Admin)</li>
 *   <li>Getter/setter hoạt động đúng</li>
 *   <li>Ban/Unban tài khoản</li>
 *   <li>printInfo() đa hình — không crash với bất kỳ loại nào</li>
 * </ul>
 * </p>
 *
 * <p>Không cần database — tất cả test thuần in-memory.</p>
 */
class UserHierarchyTest {

    // ── Role đúng theo loại ───────────────────────────────────────

    /**
     * Bidder được tạo phải có role BIDDER.
     * Kiểm tra constructor gán đúng role.
     */
    @Test
    @DisplayName("Bidder có role BIDDER")
    void bidderHasCorrectRole() {
        Bidder b = new Bidder("id-1", "bidder1", "pass"); // Tạo Bidder với ID, username, password
        assertEquals(UserRole.BIDDER, b.getRole()); // Role phải là BIDDER
    }

    /**
     * Seller được tạo phải có role SELLER.
     */
    @Test
    @DisplayName("Seller có role SELLER")
    void sellerHasCorrectRole() {
        Seller s = new Seller("id-2", "seller1", "pass"); // Tạo Seller
        assertEquals(UserRole.SELLER, s.getRole()); // Role phải là SELLER
    }

    /**
     * Admin được tạo phải có role ADMIN.
     */
    @Test
    @DisplayName("Admin có role ADMIN")
    void adminHasCorrectRole() {
        Admin a = new Admin("id-3", "admin", "pass"); // Tạo Admin
        assertEquals(UserRole.ADMIN, a.getRole()); // Role phải là ADMIN
    }

    // ── Getters ───────────────────────────────────────────────────

    /**
     * getId() phải trả về đúng ID được truyền vào constructor.
     */
    @Test
    @DisplayName("getId trả về đúng ID")
    void getIdReturnsCorrectId() {
        Bidder b = new Bidder("test-id-123", "user", "pass"); // Tạo Bidder với ID cụ thể
        assertEquals("test-id-123", b.getId()); // getId() phải trả về đúng "test-id-123"
    }

    /**
     * getUsername() phải trả về đúng username được truyền vào constructor.
     */
    @Test
    @DisplayName("getUsername trả về đúng username")
    void getUsernameReturnsCorrectUsername() {
        Seller s = new Seller("id", "my_seller", "pass"); // Tạo Seller với username "my_seller"
        assertEquals("my_seller", s.getUsername()); // getUsername() phải trả về "my_seller"
    }

    /**
     * getHashedPassword() phải trả về password đã được lưu (hash hoặc plain trong test).
     */
    @Test
    @DisplayName("getHashedPassword trả về password đã lưu")
    void getHashedPasswordReturnsPassword() {
        Bidder b = new Bidder("id", "user", "hashed_pass"); // Password giả lập đã hash
        assertEquals("hashed_pass", b.getHashedPassword()); // Phải trả về đúng password đã lưu
    }

    /**
     * setFullName() lưu họ tên và getFullName() trả về đúng.
     */
    @Test
    @DisplayName("setFullName và getFullName hoạt động đúng")
    void fullNameSetterGetterWorks() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setFullName("Nguyen Van An"); // Đặt họ tên đầy đủ
        assertEquals("Nguyen Van An", b.getFullName()); // Phải trả về đúng họ tên
    }

    /**
     * setEmail() lưu email và getEmail() trả về đúng.
     */
    @Test
    @DisplayName("setEmail và getEmail hoạt động đúng")
    void emailSetterGetterWorks() {
        Seller s = new Seller("id", "seller", "pass");
        s.setEmail("seller@test.com"); // Đặt email
        assertEquals("seller@test.com", s.getEmail()); // Phải trả về đúng email
    }

    // ── Ban/Unban ─────────────────────────────────────────────────

    /**
     * User mới tạo mặc định không bị ban (isBanned() = false).
     * Đảm bảo constructor không tự ban user.
     */
    @Test
    @DisplayName("User mặc định không bị banned")
    void userDefaultNotBanned() {
        Bidder b = new Bidder("id", "user", "pass"); // Tạo user mới
        assertFalse(b.isBanned()); // Mặc định không bị ban
    }

    /**
     * setBanned(true) → isBanned() phải trả về true.
     * Kiểm tra Admin có thể khóa tài khoản Bidder.
     */
    @Test
    @DisplayName("setBanned(true) khóa tài khoản")
    void setBannedTrueBansUser() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setBanned(true); // Admin khóa tài khoản
        assertTrue(b.isBanned()); // User phải ở trạng thái bị khóa
    }

    /**
     * setBanned(false) sau setBanned(true) → isBanned() phải trả về false.
     * Kiểm tra Admin có thể mở khóa tài khoản đã bị ban.
     */
    @Test
    @DisplayName("setBanned(false) mở khóa tài khoản")
    void setBannedFalseUnbansUser() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setBanned(true);  // Khóa tài khoản
        b.setBanned(false); // Mở khóa lại
        assertFalse(b.isBanned()); // Phải không bị ban sau khi mở khóa
    }

    // ── Polymorphism ──────────────────────────────────────────────

    /**
     * printInfo() là abstract trong User → mỗi loại override riêng.
     * Kiểm tra đa hình: cùng lời gọi printInfo() nhưng hành vi khác nhau.
     * Đảm bảo không crash với bất kỳ loại User nào.
     */
    @Test
    @DisplayName("printInfo không ném exception với cả 3 loại")
    void printInfoWorksForAllTypes() {
        // Mảng User chứa cả 3 loại con — thể hiện đa hình
        User[] users = {
            new Bidder("id1", "bidder", "pass"), // Bidder.printInfo()
            new Seller("id2", "seller", "pass"), // Seller.printInfo()
            new Admin("id3",  "admin",  "pass")  // Admin.printInfo()
        };
        for (User u : users) {
            // Mỗi loại phải override printInfo() đúng — không crash
            assertDoesNotThrow(() -> u.printInfo());
        }
    }

    /**
     * Ba loại user khác nhau hoàn toàn về role, dù cùng là User.
     * Kiểm tra role của mỗi loại là duy nhất.
     */
    @Test
    @DisplayName("Ba loại user khác nhau về role nhưng đều là User")
    void allAreUsersWithDifferentRoles() {
        User bidder = new Bidder("1", "b", "p"); // Vai trò BIDDER
        User seller = new Seller("2", "s", "p"); // Vai trò SELLER
        User admin  = new Admin("3",  "a", "p"); // Vai trò ADMIN

        // Ba vai trò phải hoàn toàn khác nhau
        assertNotEquals(bidder.getRole(), seller.getRole()); // BIDDER ≠ SELLER
        assertNotEquals(seller.getRole(), admin.getRole());  // SELLER ≠ ADMIN
        assertNotEquals(bidder.getRole(), admin.getRole());  // BIDDER ≠ ADMIN
    }
}
