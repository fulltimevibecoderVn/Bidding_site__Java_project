package com.bidvault.util;

import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.DatabaseManager;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.UserRepository;
import com.bidvault.AUCTION_CORE.Auction;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Art;
import com.bidvault.ITEM_HIERACHY.Vehicle;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import com.bidvault.USER_HIERACHY.UserRole;

import java.time.LocalDateTime;

/**
 * SeedData — tạo dữ liệu mẫu vào DB để test app.
 *
 * Chạy 1 lần: mvn exec:java -Dexec.mainClass="com.bidvault.util.SeedData"
 * Hoặc gọi SeedData.run() trong App.java khi khởi động (chỉ nếu DB rỗng).
 */
public class SeedData {

    public static void main(String[] args) {
        run();
    }

    public static void run() {
        ItemRepository    itemRepo    = new ItemRepository();
        AuctionRepository auctionRepo = new AuctionRepository();
        UserRepository    userRepo    = new UserRepository();

        // ── Kiểm tra đã seed chưa ──────────────────────────────
        if (!itemRepo.findAll().isEmpty()) {
            System.out.println("[Seed] Đã có dữ liệu, bỏ qua seed.");
            return;
        }

        System.out.println("[Seed] Bắt đầu tạo dữ liệu mẫu...");

        // ── Tạo user mẫu ──────────────────────────────────────
        userRepo.register("seller1",  "123456", "seller1@test.com",  "Nguyễn Văn An",  UserRole.SELLER);
        userRepo.register("bidder1",  "123456", "bidder1@test.com",  "Trần Thị Bình",  UserRole.BIDDER);
        userRepo.register("bidder2",  "123456", "bidder2@test.com",  "Lê Minh Châu",   UserRole.BIDDER);

        // Lấy ID seller để gán cho item
        var seller = userRepo.findByUsername("seller1");
        String sellerId = seller != null ? seller.getId() : "seller-unknown";

        // ── Tạo items ──────────────────────────────────────────
        Electronics macbook = new Electronics("MacBook Pro M3 14\"", 25_000_000, "Apple");
        macbook.setSellerId(sellerId);
        macbook.setDescription("Apple");
        itemRepo.save(macbook);

        Art tranh = new Art("Tranh Bình Minh #7", 5_000_000, "Nguyễn Trung");
        tranh.setSellerId(sellerId);
        tranh.setDescription("Nguyễn Trung");
        itemRepo.save(tranh);

        Vehicle honda = new Vehicle("Honda Civic RS 2022", 450_000_000, "Honda");
        honda.setSellerId(sellerId);
        honda.setDescription("Honda");
        itemRepo.save(honda);

        Electronics sony = new Electronics("Sony Alpha A7 IV", 18_000_000, "Sony");
        sony.setSellerId(sellerId);
        sony.setDescription("Sony");
        itemRepo.save(sony);

        Electronics seiko = new Electronics("Đồng hồ Seiko Presage", 8_000_000, "Seiko");
        seiko.setSellerId(sellerId);
        seiko.setDescription("Seiko");
        itemRepo.save(seiko);

        // ── Tạo auctions ───────────────────────────────────────
        // Phiên 1: đang RUNNING, kết thúc sau 2 giờ
        Auction a1 = new Auction(macbook.getId(), 25_000_000,
                LocalDateTime.now().plusHours(2));
        a1.start();
        auctionRepo.save(a1);

        // Phiên 2: đang RUNNING, kết thúc sau 45 phút (sắp kết thúc)
        Auction a2 = new Auction(tranh.getId(), 5_000_000,
                LocalDateTime.now().plusMinutes(45));
        a2.start();
        auctionRepo.save(a2);

        // Phiên 3: OPEN, bắt đầu sau 6 giờ
        Auction a3 = new Auction(honda.getId(), 450_000_000,
                LocalDateTime.now().plusHours(6));
        auctionRepo.save(a3);  // không start() → giữ OPEN

        // Phiên 4: đang RUNNING, kết thúc sau 3 giờ
        Auction a4 = new Auction(sony.getId(), 18_000_000,
                LocalDateTime.now().plusHours(3));
        a4.start();
        auctionRepo.save(a4);

        // Phiên 5: OPEN, bắt đầu sau 4 giờ
        Auction a5 = new Auction(seiko.getId(), 8_000_000,
                LocalDateTime.now().plusHours(4));
        auctionRepo.save(a5);

        System.out.println("[Seed] ✅ Đã tạo: 3 users, 5 items, 5 auctions");
        System.out.println("[Seed] Tài khoản test:");
        System.out.println("  admin   / admin123  (ADMIN)");
        System.out.println("  seller1 / 123456    (SELLER)");
        System.out.println("  bidder1 / 123456    (BIDDER)");
        System.out.println("  bidder2 / 123456    (BIDDER)");
    }
}
