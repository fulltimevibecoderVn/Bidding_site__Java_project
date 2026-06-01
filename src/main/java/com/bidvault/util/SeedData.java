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

public class SeedData {

    public static void main(String[] args) {
        run();
    }

    public static void run() {

        ItemRepository    itemRepo    = new ItemRepository();
        AuctionRepository auctionRepo = new AuctionRepository();
        UserRepository    userRepo    = new UserRepository();

        if (!itemRepo.findAll().isEmpty()) {
            System.out.println("[Seed] Đã có dữ liệu, bỏ qua seed.");
            return;
        }

        System.out.println("[Seed] Bắt đầu tạo dữ liệu mẫu...");

        userRepo.register("seller1",  "123456", "seller1@test.com",  "Nguyễn Văn An",  UserRole.SELLER);
        userRepo.register("bidder1",  "123456", "bidder1@test.com",  "Trần Thị Bình",  UserRole.BIDDER);
        userRepo.register("bidder2",  "123456", "bidder2@test.com",  "Lê Minh Châu",   UserRole.BIDDER);

        var seller = userRepo.findByUsername("seller1");
        String sellerId = seller != null ? seller.getId() : "seller-unknown";

        Electronics macbook = new Electronics("MacBook Pro M3 14\"", 25_000_000);
        macbook.setSellerId(sellerId);
        macbook.setDescription("Laptop cao cấp Apple, chip M3, 14 inch");
        itemRepo.save(macbook);

        Art tranh = new Art("Tranh Bình Minh #7", 5_000_000);
        tranh.setSellerId(sellerId);
        tranh.setDescription("Tranh sơn dầu, phong cảnh bình minh");
        itemRepo.save(tranh);

        Vehicle honda = new Vehicle("Honda Civic RS 2022", 450_000_000);
        honda.setSellerId(sellerId);
        honda.setDescription("Honda Civic RS 2022, màu đỏ, 15.000 km");
        itemRepo.save(honda);

        Electronics sony = new Electronics("Sony Alpha A7 IV", 18_000_000);
        sony.setSellerId(sellerId);
        sony.setDescription("Máy ảnh Sony Alpha A7 IV, full-frame mirrorless");
        itemRepo.save(sony);

        Electronics seiko = new Electronics("Đồng hồ Seiko Presage", 8_000_000);
        seiko.setSellerId(sellerId);
        seiko.setDescription("Đồng hồ Seiko Presage, automatic, made in Japan");
        itemRepo.save(seiko);

        Auction a1 = new Auction(macbook.getId(), 25_000_000, LocalDateTime.now().plusHours(2));
        a1.start();
        auctionRepo.save(a1);

        Auction a2 = new Auction(tranh.getId(), 5_000_000, LocalDateTime.now().plusMinutes(45));
        a2.start();
        auctionRepo.save(a2);

        Auction a3 = new Auction(honda.getId(), 450_000_000, LocalDateTime.now().plusHours(6));
        auctionRepo.save(a3);

        Auction a4 = new Auction(sony.getId(), 18_000_000, LocalDateTime.now().plusHours(3));
        a4.start();
        auctionRepo.save(a4);

        Auction a5 = new Auction(seiko.getId(), 8_000_000, LocalDateTime.now().plusHours(4));
        auctionRepo.save(a5);

        System.out.println("[Seed] ✅ Đã tạo: 3 users, 5 items, 5 auctions");
        System.out.println("[Seed] Tài khoản test:");
        System.out.println("  admin   / admin123  (ADMIN)");
        System.out.println("  seller1 / 123456    (SELLER)");
        System.out.println("  bidder1 / 123456    (BIDDER)");
        System.out.println("  bidder2 / 123456    (BIDDER)");
    }
}
