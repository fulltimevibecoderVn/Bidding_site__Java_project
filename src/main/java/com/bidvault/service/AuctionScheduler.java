package com.bidvault.service;

import com.bidvault.AUCTION_CORE.Auction;
import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.DATA.AuctionRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * AuctionScheduler — chạy ngầm, tự động đóng phiên khi hết giờ.
 *
 * Dùng Singleton pattern, khởi động từ App.java một lần duy nhất.
 * Kiểm tra mỗi 30 giây, đóng phiên RUNNING có endTime đã qua.
 */
public class AuctionScheduler {

    private static volatile AuctionScheduler instance; // volatile: bắt buộc cho Double-Checked Locking
    private final ScheduledExecutorService executor;
    private final AuctionRepository auctionRepo;
    private final AuctionService    auctionService;

    private AuctionScheduler() {
        this.auctionRepo    = new AuctionRepository();
        this.auctionService = AuctionService.getInstance();
        // Daemon thread: tự tắt khi app tắt, không cần cleanup thủ công
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "auction-scheduler");
            t.setDaemon(true);
            return t;
        });
    }

    public static AuctionScheduler getInstance() {
        if (instance == null) {
            synchronized (AuctionScheduler.class) {
                if (instance == null) {
                    instance = new AuctionScheduler();
                }
            }
        }
        return instance;
    }

    /**
     * Bắt đầu chạy scheduler.
     * Gọi 1 lần trong App.start() sau SeedData.run().
     */
    public void start() {
        // Chạy ngay sau 5 giây, sau đó lặp mỗi 30 giây
        executor.scheduleAtFixedRate(this::tick, 5, 30, TimeUnit.SECONDS);
        System.out.println("[Scheduler] Đã khởi động — kiểm tra phiên mỗi 30 giây.");
    }

    /**
     * 1 lần kiểm tra: load tất cả phiên RUNNING, đóng cái nào đã hết giờ.
     */
    private void tick() {
        try {
            List<Auction> active = auctionRepo.findActive();
            LocalDateTime now    = LocalDateTime.now();
            int closed = 0;

            for (Auction dbAuction : active) {
                if (dbAuction.getStatus() != AuctionStatus.RUNNING) continue;
                if (dbAuction.getEndTime() == null) continue;

                if (now.isAfter(dbAuction.getEndTime())) {
                    // BUG FIX: phải finish() trên object đang có trong cache (nếu có),
                    // không phải object mới load từ DB — để bidLock thực sự ngăn race condition.
                    // Dùng finishAuction() của AuctionService để đồng thời update DB + cache.
                    try {
                        auctionService.finishAuction(dbAuction.getId());
                    } catch (Exception e) {
                        // Phiên đã kết thúc trước đó hoặc không tồn tại trong cache → update DB trực tiếp
                        dbAuction.finish();
                        auctionRepo.update(dbAuction);
                        auctionService.evictFromCache(dbAuction.getId());
                    }
                    closed++;
                    System.out.println("[Scheduler] Đã đóng phiên: " + dbAuction.getId()
                            + " | Giá: " + dbAuction.getCurrentPrice());
                }
            }

            if (closed > 0) {
                System.out.println("[Scheduler] Đã đóng " + closed + " phiên.");
            }

        } catch (Exception e) {
            // Không để exception dừng scheduler
            System.err.println("[Scheduler] Lỗi khi tick: " + e.getMessage());
        }
    }

    public void stop() {
        executor.shutdown();
    }
}
