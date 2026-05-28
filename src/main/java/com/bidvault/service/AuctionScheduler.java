package com.bidvault.service;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.repository.AuctionRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Scheduler chạy nền, tự động đóng phiên đấu giá khi hết giờ.
 *
 * <p>Sử dụng pattern Singleton với Double-Checked Locking. Được khởi động
 * từ {@code App.java} một lần duy nhất. Kiểm tra mỗi 30 giây và đóng các
 * phiên RUNNING có {@code endTime} đã qua.</p>
 *
 * <p>Thread scheduler được tạo dưới dạng daemon thread, tự tắt khi ứng dụng
 * tắt mà không cần cleanup thủ công.</p>
 */
public class AuctionScheduler {

    /**
     * Instance duy nhất của Singleton; {@code volatile} bắt buộc cho Double-Checked Locking.
     */
    private static volatile AuctionScheduler instance;

    /** Executor chạy task định kỳ trên một thread duy nhất. */
    private final ScheduledExecutorService executor;

    /** Repository đọc danh sách phiên từ DB. */
    private final AuctionRepository auctionRepo;

    /** Service xử lý nghiệp vụ kết thúc phiên và quản lý cache. */
    private final AuctionService    auctionService;

    /**
     * Khởi tạo scheduler với thread daemon và kết nối đến các dependency.
     */
    private AuctionScheduler() {
        this.auctionRepo    = new AuctionRepository();
        this.auctionService = AuctionService.getInstance();
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "auction-scheduler");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Trả về instance duy nhất của {@code AuctionScheduler} theo pattern Singleton.
     *
     * @return instance singleton
     */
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
     * Bắt đầu chạy scheduler: chờ 5 giây rồi chạy lần đầu, sau đó lặp mỗi 30 giây.
     * Nên gọi một lần duy nhất trong {@code App.start()} sau khi seed dữ liệu xong.
     */
    public void start() {
        executor.scheduleAtFixedRate(this::tick, 5, 30, TimeUnit.SECONDS);
        System.out.println("[Scheduler] Đã khởi động — kiểm tra phiên mỗi 30 giây.");
    }

    /**
     * Một lần kiểm tra: tải tất cả phiên RUNNING từ DB, đóng những phiên đã hết thời gian.
     *
     * <p>Ưu tiên dùng {@link AuctionService#finishAuction} để đồng thời cập nhật DB và cache.
     * Nếu phiên không có trong cache (đã evict), fallback về cập nhật DB trực tiếp.</p>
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
                    // Ưu tiên finishAuction() để đồng bộ cả cache lẫn DB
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

    /**
     * Dừng scheduler, hủy các task đang chờ.
     * Nên gọi khi ứng dụng tắt nếu không dùng daemon thread.
     */
    public void stop() {
        executor.shutdown();
    }
}
