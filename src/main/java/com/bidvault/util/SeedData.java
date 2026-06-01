package com.bidvault.util;

import com.bidvault.repository.AuctionRepository;
import com.bidvault.repository.ItemRepository;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.item.Electronics;
import com.bidvault.domain.item.Art;
import com.bidvault.domain.item.Vehicle;
import com.bidvault.domain.user.UserRole;

import java.time.LocalDateTime;

/**
 * Tiện ích tạo dữ liệu mẫu (seed data) vào DB để test và demo ứng dụng.
 *
 * <p><b>Mục đích:</b> Khi chạy ứng dụng lần đầu với DB trống, SeedData tạo sẵn:
 * <ul>
 *   <li>3 user mẫu: seller1, bidder1, bidder2</li>
 *   <li>5 sản phẩm: Electronics (2), Art (1), Vehicle (1), Electronics (1)</li>
 *   <li>5 phiên đấu giá: 3 RUNNING, 2 OPEN</li>
 * </ul>
 * </p>
 *
 * <p><b>Idempotent:</b> Kiểm tra items đã có hay chưa trước khi seed.
 * Gọi run() nhiều lần vẫn an toàn — chỉ seed 1 lần duy nhất.
 * Admin account ("admin"/"admin123") được tạo bởi DatabaseManager.seedDefaultAdmin().</p>
 *
 * <p><b>Cách chạy độc lập:</b>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.SeedData"
 * </pre>
 * Hoặc được gọi tự động từ App.start() khi khởi động.</p>
 *
 * <p><b>Tài khoản test sau khi seed:</b>
 * <ul>
 *   <li>admin   / admin123 (ADMIN — do DatabaseManager.seedDefaultAdmin tạo)</li>
 *   <li>seller1 / 123456   (SELLER)</li>
 *   <li>bidder1 / 123456   (BIDDER)</li>
 *   <li>bidder2 / 123456   (BIDDER)</li>
 * </ul>
 * </p>
 */
public class SeedData {

    /**
     * Hàm main — chạy seed dữ liệu độc lập (không cần khởi động UI).
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        run(); // Chỉ gọi run() — toàn bộ logic ở đó
    }

    /**
     * Tạo dữ liệu mẫu vào DB nếu chưa có.
     *
     * <p><b>Guard clause:</b> {@code if (!itemRepo.findAll().isEmpty()) return;}
     * — Nếu bảng items đã có dữ liệu → bỏ qua toàn bộ seed.
     * Ngăn duplicate data khi chạy app nhiều lần.</p>
     *
     * <p><b>Thứ tự tạo dữ liệu quan trọng:</b>
     * User → Item (cần sellerId từ User) → Auction (cần itemId từ Item).
     * Không thể tạo Auction trước Item vì Auction cần itemId (foreign key khái niệm).</p>
     */
    public static void run() {
        // Khởi tạo repositories để thao tác DB
        ItemRepository    itemRepo    = new ItemRepository();
        AuctionRepository auctionRepo = new AuctionRepository();
        UserRepository    userRepo    = new UserRepository();

        // Guard: nếu đã có item trong DB → đã seed rồi → bỏ qua
        if (!itemRepo.findAll().isEmpty()) {
            System.out.println("[Seed] Đã có dữ liệu, bỏ qua seed.");
            return; // Thoát sớm — không tạo thêm dữ liệu trùng lặp
        }

        System.out.println("[Seed] Bắt đầu tạo dữ liệu mẫu...");

        // ─── BƯỚC 1: Tạo user mẫu ────────────────────────────────
        // register(username, password, email, fullName, role)
        // password sẽ được hash SHA-256 trong UserRepository.register()
        userRepo.register("seller1",  "123456", "seller1@test.com",  "Nguyễn Văn An",  UserRole.SELLER);
        userRepo.register("bidder1",  "123456", "bidder1@test.com",  "Trần Thị Bình",  UserRole.BIDDER);
        userRepo.register("bidder2",  "123456", "bidder2@test.com",  "Lê Minh Châu",   UserRole.BIDDER);

        // Lấy ID của seller1 để gán vào items (sellerId = chủ sở hữu sản phẩm)
        var seller = userRepo.findByUsername("seller1"); // Truy vấn DB lấy User object
        String sellerId = seller != null ? seller.getId() : "seller-unknown"; // Fallback nếu lỗi

        // ─── BƯỚC 2: Tạo items mẫu ───────────────────────────────

        // Item 1: Laptop (Electronics)
        Electronics macbook = new Electronics("MacBook Pro M3 14\"", 25_000_000);
        macbook.setSellerId(sellerId);
        macbook.setDescription("Laptop cao cấp Apple, chip M3, 14 inch");
        itemRepo.save(macbook);

        // Item 2: Tranh nghệ thuật (Art)
        Art tranh = new Art("Tranh Bình Minh #7", 5_000_000);
        tranh.setSellerId(sellerId);
        tranh.setDescription("Tranh sơn dầu, phong cảnh bình minh");
        itemRepo.save(tranh);

        // Item 3: Ô tô (Vehicle)
        Vehicle honda = new Vehicle("Honda Civic RS 2022", 450_000_000);
        honda.setSellerId(sellerId);
        honda.setDescription("Honda Civic RS 2022, màu đỏ, 15.000 km");
        itemRepo.save(honda);

        // Item 4: Máy ảnh (Electronics)
        Electronics sony = new Electronics("Sony Alpha A7 IV", 18_000_000);
        sony.setSellerId(sellerId);
        sony.setDescription("Máy ảnh Sony Alpha A7 IV, full-frame mirrorless");
        itemRepo.save(sony);

        // Item 5: Đồng hồ (Electronics)
        Electronics seiko = new Electronics("Đồng hồ Seiko Presage", 8_000_000);
        seiko.setSellerId(sellerId);
        seiko.setDescription("Đồng hồ Seiko Presage, automatic, made in Japan");
        itemRepo.save(seiko);

        // ─── BƯỚC 3: Tạo auctions mẫu ────────────────────────────

        // Phiên 1: MacBook — RUNNING, còn 2 tiếng
        // new Auction(itemId, startPrice, endTime): khởi tạo với giá bắt đầu và thời gian kết thúc
        Auction a1 = new Auction(macbook.getId(), 25_000_000, LocalDateTime.now().plusHours(2));
        a1.start();        // OPEN → RUNNING (auction đang diễn ra)
        auctionRepo.save(a1); // INSERT vào bảng auctions

        // Phiên 2: Tranh — RUNNING, còn 45 phút (sắp kết thúc — dễ demo anti-sniping)
        Auction a2 = new Auction(tranh.getId(), 5_000_000, LocalDateTime.now().plusMinutes(45));
        a2.start();        // OPEN → RUNNING
        auctionRepo.save(a2);

        // Phiên 3: Honda — OPEN (chưa bắt đầu, bắt đầu sau 6 giờ)
        // Không gọi start() → giữ nguyên trạng thái OPEN
        Auction a3 = new Auction(honda.getId(), 450_000_000, LocalDateTime.now().plusHours(6));
        auctionRepo.save(a3); // Lưu OPEN auction

        // Phiên 4: Sony — RUNNING, còn 3 giờ
        Auction a4 = new Auction(sony.getId(), 18_000_000, LocalDateTime.now().plusHours(3));
        a4.start();
        auctionRepo.save(a4);

        // Phiên 5: Seiko — OPEN, bắt đầu sau 4 giờ
        Auction a5 = new Auction(seiko.getId(), 8_000_000, LocalDateTime.now().plusHours(4));
        auctionRepo.save(a5); // OPEN — chưa start()

        // Log kết quả và hướng dẫn đăng nhập
        System.out.println("[Seed] ✅ Đã tạo: 3 users, 5 items, 5 auctions");
        System.out.println("[Seed] Tài khoản test:");
        System.out.println("  admin   / admin123  (ADMIN)");    // Tạo bởi DatabaseManager.seedDefaultAdmin
        System.out.println("  seller1 / 123456    (SELLER)");   // Tạo bởi SeedData
        System.out.println("  bidder1 / 123456    (BIDDER)");
        System.out.println("  bidder2 / 123456    (BIDDER)");
    }
}
