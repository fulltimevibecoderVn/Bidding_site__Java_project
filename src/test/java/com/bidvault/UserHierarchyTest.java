package com.bidvault;

import com.bidvault.USER_HIERACHY.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho User Hierarchy.
 * Test: Bidder, Seller, Admin kế thừa từ User
 */
class UserHierarchyTest {

    // ── Role đúng theo loại ───────────────────────────────────────

    @Test
    @DisplayName("Bidder có role BIDDER")
    void bidderHasCorrectRole() {
        Bidder b = new Bidder("id-1", "bidder1", "pass");
        assertEquals(UserRole.BIDDER, b.getRole());
    }

    @Test
    @DisplayName("Seller có role SELLER")
    void sellerHasCorrectRole() {
        Seller s = new Seller("id-2", "seller1", "pass");
        assertEquals(UserRole.SELLER, s.getRole());
    }

    @Test
    @DisplayName("Admin có role ADMIN")
    void adminHasCorrectRole() {
        Admin a = new Admin("id-3", "admin", "pass");
        assertEquals(UserRole.ADMIN, a.getRole());
    }

    // ── Getters ───────────────────────────────────────────────────

    @Test
    @DisplayName("getId trả về đúng ID")
    void getIdReturnsCorrectId() {
        Bidder b = new Bidder("test-id-123", "user", "pass");
        assertEquals("test-id-123", b.getId());
    }

    @Test
    @DisplayName("getUsername trả về đúng username")
    void getUsernameReturnsCorrectUsername() {
        Seller s = new Seller("id", "my_seller", "pass");
        assertEquals("my_seller", s.getUsername());
    }

    @Test
    @DisplayName("getHashedPassword trả về password đã lưu")
    void getHashedPasswordReturnsPassword() {
        Bidder b = new Bidder("id", "user", "hashed_pass");
        assertEquals("hashed_pass", b.getHashedPassword());
    }

    @Test
    @DisplayName("setFullName và getFullName hoạt động đúng")
    void fullNameSetterGetterWorks() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setFullName("Nguyen Van An");
        assertEquals("Nguyen Van An", b.getFullName());
    }

    @Test
    @DisplayName("setEmail và getEmail hoạt động đúng")
    void emailSetterGetterWorks() {
        Seller s = new Seller("id", "seller", "pass");
        s.setEmail("seller@test.com");
        assertEquals("seller@test.com", s.getEmail());
    }

    // ── Ban/Unban ─────────────────────────────────────────────────

    @Test
    @DisplayName("User mặc định không bị banned")
    void userDefaultNotBanned() {
        Bidder b = new Bidder("id", "user", "pass");
        assertFalse(b.isBanned());
    }

    @Test
    @DisplayName("setBanned(true) khóa tài khoản")
    void setBannedTrueBansUser() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setBanned(true);
        assertTrue(b.isBanned());
    }

    @Test
    @DisplayName("setBanned(false) mở khóa tài khoản")
    void setBannedFalseUnbansUser() {
        Bidder b = new Bidder("id", "user", "pass");
        b.setBanned(true);
        b.setBanned(false);
        assertFalse(b.isBanned());
    }

    // ── Polymorphism ──────────────────────────────────────────────

    @Test
    @DisplayName("printInfo không ném exception với cả 3 loại")
    void printInfoWorksForAllTypes() {
        User[] users = {
            new Bidder("id1", "bidder", "pass"),
            new Seller("id2", "seller", "pass"),
            new Admin("id3",  "admin",  "pass")
        };
        for (User u : users) {
            assertDoesNotThrow(() -> u.printInfo());
        }
    }

    @Test
    @DisplayName("Ba loại user khác nhau về role nhưng đều là User")
    void allAreUsersWithDifferentRoles() {
        User bidder = new Bidder("1", "b", "p");
        User seller = new Seller("2", "s", "p");
        User admin  = new Admin("3",  "a", "p");

        assertNotEquals(bidder.getRole(), seller.getRole());
        assertNotEquals(seller.getRole(), admin.getRole());
        assertNotEquals(bidder.getRole(), admin.getRole());
    }
}
