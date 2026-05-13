package com.bidvault;

import com.bidvault.DATA.DatabaseManager;
import com.bidvault.DATA.UserRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.AUCTION_CORE.Auction;
import com.bidvault.AUCTION_CORE.AuctionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho tầng Database (Repository + DatabaseManager).
 * Kết nối SQLite thật và kiểm tra CRUD.
 *
 * Chạy: mvn test
 */
class DatabaseTest {

    private UserRepository    userRepo;
    private ItemRepository    itemRepo;
    private AuctionRepository auctionRepo;

    @BeforeEach
    void setUp() {
        userRepo    = new UserRepository();
        itemRepo    = new ItemRepository();
        auctionRepo = new AuctionRepository();
    }

    // ══ DatabaseManager ══════════════════════════════════════════

    @Test
    @DisplayName("DatabaseManager kết nối thành công")
    void databaseManagerConnects() {
        assertNotNull(DatabaseManager.getInstance());
        assertNotNull(DatabaseManager.getInstance().getConnection());
    }

    @Test
    @DisplayName("hashPassword trả về chuỗi 64 ký tự hex (SHA-256)")
    void hashPasswordReturnsSha256() {
        String hash = DatabaseManager.hashPassword("password123");
        assertNotNull(hash);
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]+"), "Hash phải là hex string");
    }

    @Test
    @DisplayName("hashPassword nhất quán: cùng input → cùng output")
    void hashPasswordIsConsistent() {
        String h1 = DatabaseManager.hashPassword("test");
        String h2 = DatabaseManager.hashPassword("test");
        assertEquals(h1, h2);
    }

    @Test
    @DisplayName("hashPassword khác nhau với input khác nhau")
    void hashPasswordDifferentInputsDifferentOutputs() {
        String h1 = DatabaseManager.hashPassword("pass1");
        String h2 = DatabaseManager.hashPassword("pass2");
        assertNotEquals(h1, h2);
    }

    // ══ UserRepository ════════════════════════════════════════════

    @Test
    @DisplayName("Đăng ký user mới thành công")
    void registerUserSuccess() {
        String username = "test_db_" + System.currentTimeMillis();
        User user = userRepo.register(username, "pass123",
                "test@db.com", "Test User", UserRole.BIDDER);
        assertNotNull(user);
        assertEquals(username, user.getUsername());
        assertEquals(UserRole.BIDDER, user.getRole());
    }

    @Test
    @DisplayName("Đăng ký username trùng trả về null")
    void registerDuplicateUsernameReturnsNull() {
        String username = "dup_" + System.currentTimeMillis();
        userRepo.register(username, "pass", "e@test.com", "User", UserRole.BIDDER);
        User dup = userRepo.register(username, "pass2", "e2@test.com", "User2", UserRole.BIDDER);
        assertNull(dup);
    }

    @Test
    @DisplayName("findByUsername tìm đúng user")
    void findByUsernameReturnsCorrectUser() {
        String username = "find_" + System.currentTimeMillis();
        userRepo.register(username, "pass", "e@test.com", "Find User", UserRole.SELLER);
        User found = userRepo.findByUsername(username);
        assertNotNull(found);
        assertEquals(username, found.getUsername());
        assertEquals(UserRole.SELLER, found.getRole());
    }

    @Test
    @DisplayName("findByUsername trả về null nếu không tồn tại")
    void findByUsernameReturnsNullIfNotFound() {
        User found = userRepo.findByUsername("nonexistent_xyz_999");
        assertNull(found);
    }

    @Test
    @DisplayName("existsByUsername trả về true nếu có")
    void existsByUsernameReturnsTrueIfExists() {
        String username = "exists_" + System.currentTimeMillis();
        userRepo.register(username, "pass", "e@test.com", "User", UserRole.BIDDER);
        assertTrue(userRepo.existsByUsername(username));
    }

    @Test
    @DisplayName("existsByUsername trả về false nếu không có")
    void existsByUsernameReturnsFalseIfNotExists() {
        assertFalse(userRepo.existsByUsername("not_exists_abc_999"));
    }

    @Test
    @DisplayName("findAll trả về danh sách không rỗng (có admin mặc định)")
    void findAllReturnsNonEmpty() {
        List<User> users = userRepo.findAll();
        assertNotNull(users);
        assertFalse(users.isEmpty(), "Phải có ít nhất admin mặc định");
    }

    @Test
    @DisplayName("setBanned lưu trạng thái bị khóa vào DB")
    void setBannedPersistsToDb() {
        String username = "ban_" + System.currentTimeMillis();
        User user = userRepo.register(username, "pass", "e@test.com", "Ban User", UserRole.BIDDER);
        assertNotNull(user);

        userRepo.setBanned(user.getId(), true);
        User refetched = userRepo.findByUsername(username);
        assertNotNull(refetched);
        assertTrue(refetched.isBanned());

        // Mở khóa lại
        userRepo.setBanned(user.getId(), false);
        User unbanned = userRepo.findByUsername(username);
        assertFalse(unbanned.isBanned());
    }

    // ══ ItemRepository ════════════════════════════════════════════

    @Test
    @DisplayName("Lưu item mới thành công")
    void saveItemSuccess() {
        Electronics item = new Electronics("Test Item " + System.currentTimeMillis(),
                5_000_000, "TestBrand");
        item.setSellerId("seller-test");
        item.setDescription("TestBrand");

        Item saved = itemRepo.save(item);
        assertNotNull(saved);
        assertEquals(item.getName(), saved.getName());
    }

    @Test
    @DisplayName("findById tìm đúng item")
    void findItemByIdSuccess() {
        Electronics item = new Electronics("Find Me " + System.currentTimeMillis(),
                3_000_000, "Brand");
        item.setSellerId("s-001");
        item.setDescription("Brand");
        itemRepo.save(item);

        Item found = itemRepo.findById(item.getId());
        assertNotNull(found);
        assertEquals(item.getId(), found.getId());
    }

    @Test
    @DisplayName("findAll trả về danh sách")
    void findAllItemsReturnsList() {
        List<Item> items = itemRepo.findAll();
        assertNotNull(items);
    }

    @Test
    @DisplayName("delete xóa item thành công")
    void deleteItemSuccess() {
        Electronics item = new Electronics("Delete Me " + System.currentTimeMillis(),
                1_000_000, "Brand");
        item.setSellerId("s-001");
        item.setDescription("Brand");
        itemRepo.save(item);

        boolean deleted = itemRepo.delete(item.getId());
        assertTrue(deleted);
        assertNull(itemRepo.findById(item.getId()));
    }

    // ══ AuctionRepository ════════════════════════════════════════

    @Test
    @DisplayName("Lưu auction mới thành công")
    void saveAuctionSuccess() {
        Electronics item = new Electronics("Auction Item " + System.currentTimeMillis(),
                10_000_000, "Brand");
        item.setSellerId("s-001");
        item.setDescription("Brand");
        itemRepo.save(item);

        Auction auction = new Auction(item.getId(), 10_000_000,
                LocalDateTime.now().plusHours(24));
        auction.start();
        Auction saved = auctionRepo.save(auction);
        assertNotNull(saved);
    }

    @Test
    @DisplayName("findActive chỉ trả về phiên RUNNING hoặc OPEN")
    void findActiveReturnsOnlyActiveAuctions() {
        List<Auction> active = auctionRepo.findActive();
        assertNotNull(active);
        for (Auction a : active) {
            assertTrue(
                a.getStatus() == AuctionStatus.RUNNING ||
                a.getStatus() == AuctionStatus.OPEN,
                "findActive chỉ được trả về RUNNING hoặc OPEN"
            );
        }
    }

    @Test
    @DisplayName("saveBid lưu bid vào DB và cập nhật current_price")
    void saveBidUpdatesCurrentPrice() {
        Electronics item = new Electronics("Bid Test " + System.currentTimeMillis(),
                5_000_000, "Brand");
        item.setSellerId("s-bid");
        item.setDescription("Brand");
        itemRepo.save(item);

        Auction auction = new Auction(item.getId(), 5_000_000,
                LocalDateTime.now().plusHours(1));
        auction.start();
        auctionRepo.save(auction);

        boolean bidSaved = auctionRepo.saveBid(auction.getId(), "bidder-001", 6_000_000);
        assertTrue(bidSaved);

        // Verify current_price được cập nhật
        Auction updated = auctionRepo.findById(auction.getId());
        assertNotNull(updated);
        assertEquals(6_000_000, updated.getCurrentPrice(), 0.01);
    }
}
