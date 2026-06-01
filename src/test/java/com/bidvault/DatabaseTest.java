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
 * Integration tests cho tầng Repository — kiểm tra CRUD trực tiếp với MySQL.
 *
 * <p>Tất cả test cần MySQL đang chạy.
 * Nếu không có MySQL, tất cả test tự động <b>SKIP</b> — không fail đỏ.</p>
 *
 * <p>Mỗi test tạo dữ liệu riêng (username/item unique theo timestamp)
 * để tránh conflict khi chạy song song hoặc nhiều lần.</p>
 */
@Tag("integration") // Tag để lọc chạy riêng: mvn test -Dgroups=integration
class DatabaseTest {

    /** Repository thao tác bảng users trong DB. */
    private UserRepository    userRepo;
    /** Repository thao tác bảng items trong DB. */
    private ItemRepository    itemRepo;
    /** Repository thao tác bảng auctions và bids trong DB. */
    private AuctionRepository auctionRepo;

    /**
     * Trước mỗi test: kết nối DB và khởi tạo repository.
     * Nếu MySQL không available → SKIP tất cả test trong class này.
     */
    @BeforeEach
    void setUp() {
        try { DatabaseManager.getInstance(); } // Thử kết nối MySQL
        catch (Exception e) {
            // Không kết nối được → bỏ qua test (không fail CI)
            assumeTrue(false, "MySQL không available — bỏ qua integration tests");
        }
        userRepo    = new UserRepository();    // Repository CRUD người dùng
        itemRepo    = new ItemRepository();    // Repository CRUD sản phẩm
        auctionRepo = new AuctionRepository(); // Repository CRUD phiên đấu giá và bid
    }

    // ── Kiểm tra DatabaseManager ──────────────────────────────────

    /**
     * DatabaseManager.getInstance() phải trả về connection không null khi MySQL đang chạy.
     */
    @Test @DisplayName("DatabaseManager kết nối thành công")
    void databaseManagerConnects() {
        // getInstance() đã thành công ở setUp() → connection phải không null
        assertNotNull(DatabaseManager.getInstance().getConnection());
    }

    /**
     * hashPassword("password123") phải trả về chuỗi hex SHA-256 dài 64 ký tự.
     * SHA-256 = 256 bits = 32 bytes = 64 ký tự hex.
     */
    @Test @DisplayName("hashPassword trả về SHA-256 hex 64 ký tự")
    void hashPasswordReturnsSha256() {
        String hash = DatabaseManager.hashPassword("password123"); // Hash bằng SHA-256
        assertEquals(64, hash.length());         // SHA-256 luôn có 64 ký tự hex
        assertTrue(hash.matches("[0-9a-f]+")); // Chỉ gồm ký tự hex lowercase
    }

    /**
     * Cùng input → cùng hash (deterministic). Đảm bảo đăng nhập sẽ hoạt động đúng.
     */
    @Test @DisplayName("hashPassword nhất quán")
    void hashPasswordIsConsistent() {
        // Hash "test" hai lần → phải cho cùng kết quả
        assertEquals(DatabaseManager.hashPassword("test"), DatabaseManager.hashPassword("test"));
    }

    // ── Kiểm tra UserRepository ───────────────────────────────────

    /**
     * Đăng ký user mới với username unique → phải trả về User hợp lệ.
     */
    @Test @DisplayName("Đăng ký user mới thành công")
    void registerUserSuccess() {
        // Tạo username unique theo timestamp để tránh conflict
        String username = "test_db_" + System.currentTimeMillis();
        // Đăng ký user mới vào DB
        User user = userRepo.register(username, "pass123", "t@db.com", "Test User", UserRole.BIDDER);
        assertNotNull(user);                        // Phải trả về User (không null)
        assertEquals(username, user.getUsername()); // Username phải khớp với dữ liệu đăng ký
    }

    /**
     * findByUsername() phải tìm đúng user vừa đăng ký theo username.
     */
    @Test @DisplayName("findByUsername tìm đúng user")
    void findByUsernameReturnsCorrectUser() {
        // Tạo username unique và đăng ký
        String username = "find_" + System.currentTimeMillis();
        userRepo.register(username, "pass", "e@test.com", "Find User", UserRole.SELLER);
        // Tìm lại user vừa đăng ký theo username
        User found = userRepo.findByUsername(username);
        assertNotNull(found);                                  // Phải tìm thấy
        assertEquals(UserRole.SELLER, found.getRole());       // Role phải là SELLER như khi đăng ký
    }

    // ── Kiểm tra ItemRepository ───────────────────────────────────

    /**
     * Lưu sản phẩm mới vào DB → phải trả về Item hợp lệ.
     */
    @Test @DisplayName("Lưu item mới thành công")
    void saveItemSuccess() {
        // Tạo item Electronics với tên unique theo timestamp
        Electronics item = new Electronics("Test Item " + System.currentTimeMillis(), 5_000_000);
        item.setSellerId("s-001");   // Gán seller ID (bắt buộc)
        item.setDescription("desc"); // Mô tả sản phẩm
        // Lưu item vào DB — phải không null (có thể là item vừa lưu hoặc ID mới)
        assertNotNull(itemRepo.save(item));
    }

    // ── Kiểm tra AuctionRepository ────────────────────────────────

    /**
     * findActive() chỉ được trả về phiên đang RUNNING hoặc OPEN.
     * Không được trả về FINISHED, CANCELED, PAID.
     */
    @Test @DisplayName("findActive chỉ trả về RUNNING hoặc OPEN")
    void findActiveReturnsOnlyActiveAuctions() {
        // Kiểm tra tất cả phiên "active" trong DB
        for (Auction a : auctionRepo.findActive()) {
            // Mỗi phiên phải là RUNNING hoặc OPEN — không được là trạng thái khác
            assertTrue(a.getStatus() == AuctionStatus.RUNNING || a.getStatus() == AuctionStatus.OPEN);
        }
    }

    /**
     * saveBid() phải cập nhật current_price trong DB sau khi có bid mới.
     *
     * <p>Luồng test:
     * <ol>
     *   <li>Tạo item → lưu vào DB</li>
     *   <li>Tạo auction với item → lưu vào DB</li>
     *   <li>Gọi saveBid() với giá 6 triệu</li>
     *   <li>Load lại auction từ DB → currentPrice phải là 6 triệu</li>
     * </ol>
     * </p>
     */
    @Test @DisplayName("saveBid cập nhật current_price")
    void saveBidUpdatesCurrentPrice() {
        // Tạo item và lưu vào DB
        Electronics item = new Electronics("Bid Test " + System.currentTimeMillis(), 5_000_000);
        item.setSellerId("s-bid");   // Seller ID cho item
        item.setDescription("desc"); // Mô tả
        itemRepo.save(item);          // Lưu item vào DB

        // Tạo auction với item vừa tạo, kết thúc sau 1 giờ
        Auction auction = new Auction(item.getId(), 5_000_000, LocalDateTime.now().plusHours(1));
        auction.start();              // Chuyển sang RUNNING để có thể bid
        auctionRepo.save(auction);    // Lưu auction vào DB

        // Gọi saveBid() với giá 6 triệu — phải trả về true (thành công)
        assertTrue(auctionRepo.saveBid(auction.getId(), "bidder-001", 6_000_000));

        // Load lại auction từ DB để kiểm tra current_price đã được cập nhật
        Auction updated = auctionRepo.findById(auction.getId());
        assertNotNull(updated); // Phải tìm thấy auction
        // currentPrice trong DB phải là 6 triệu sau khi saveBid
        assertEquals(6_000_000, updated.getCurrentPrice(), 0.01); // 0.01 là delta cho double comparison
    }
}
