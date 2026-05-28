package com.bidvault;

import com.bidvault.repository.AuctionRepository;
import com.bidvault.repository.DatabaseManager;
import com.bidvault.repository.ItemRepository;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.domain.item.Electronics;
import com.bidvault.domain.item.Item;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Integration tests — cần MySQL đang chạy.
 * Nếu không có MySQL, tất cả test tự động SKIP (không fail đỏ).
 */
@Tag("integration")
class DatabaseTest {

    private UserRepository    userRepo;
    private ItemRepository    itemRepo;
    private AuctionRepository auctionRepo;

    @BeforeEach
    void setUp() {
        try { DatabaseManager.getInstance(); }
        catch (Exception e) {
            assumeTrue(false, "MySQL không available — bỏ qua integration tests");
        }
        userRepo    = new UserRepository();
        itemRepo    = new ItemRepository();
        auctionRepo = new AuctionRepository();
    }

    @Test @DisplayName("DatabaseManager kết nối thành công")
    void databaseManagerConnects() {
        assertNotNull(DatabaseManager.getInstance().getConnection());
    }

    @Test @DisplayName("hashPassword trả về SHA-256 hex 64 ký tự")
    void hashPasswordReturnsSha256() {
        String hash = DatabaseManager.hashPassword("password123");
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]+"));
    }

    @Test @DisplayName("hashPassword nhất quán")
    void hashPasswordIsConsistent() {
        assertEquals(DatabaseManager.hashPassword("test"), DatabaseManager.hashPassword("test"));
    }

    @Test @DisplayName("Đăng ký user mới thành công")
    void registerUserSuccess() {
        String username = "test_db_" + System.currentTimeMillis();
        User user = userRepo.register(username, "pass123", "t@db.com", "Test User", UserRole.BIDDER);
        assertNotNull(user);
        assertEquals(username, user.getUsername());
    }

    @Test @DisplayName("findByUsername tìm đúng user")
    void findByUsernameReturnsCorrectUser() {
        String username = "find_" + System.currentTimeMillis();
        userRepo.register(username, "pass", "e@test.com", "Find User", UserRole.SELLER);
        User found = userRepo.findByUsername(username);
        assertNotNull(found);
        assertEquals(UserRole.SELLER, found.getRole());
    }

    @Test @DisplayName("Lưu item mới thành công")
    void saveItemSuccess() {
        Electronics item = new Electronics("Test Item " + System.currentTimeMillis(), 5_000_000, "TestBrand");
        item.setSellerId("s-001");
        item.setDescription("desc");
        assertNotNull(itemRepo.save(item));
    }

    @Test @DisplayName("findActive chỉ trả về RUNNING hoặc OPEN")
    void findActiveReturnsOnlyActiveAuctions() {
        for (Auction a : auctionRepo.findActive()) {
            assertTrue(a.getStatus() == AuctionStatus.RUNNING || a.getStatus() == AuctionStatus.OPEN);
        }
    }

    @Test @DisplayName("saveBid cập nhật current_price")
    void saveBidUpdatesCurrentPrice() {
        Electronics item = new Electronics("Bid Test " + System.currentTimeMillis(), 5_000_000, "Brand");
        item.setSellerId("s-bid");
        item.setDescription("desc");
        itemRepo.save(item);

        Auction auction = new Auction(item.getId(), 5_000_000, LocalDateTime.now().plusHours(1));
        auction.start();
        auctionRepo.save(auction);

        assertTrue(auctionRepo.saveBid(auction.getId(), "bidder-001", 6_000_000));
        Auction updated = auctionRepo.findById(auction.getId());
        assertNotNull(updated);
        assertEquals(6_000_000, updated.getCurrentPrice(), 0.01);
    }
}