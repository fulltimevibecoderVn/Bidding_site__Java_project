package com.bidvault.service;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.repository.AuctionRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class AuctionScheduler {

    // Worker nền tự đóng các phiên đã quá thời gian.
    private static volatile AuctionScheduler instance;

    private final ScheduledExecutorService executor;

    private final AuctionRepository auctionRepo;

    private final AuctionService auctionService;

    private AuctionScheduler() {
        this.auctionRepo    = new AuctionRepository();
        this.auctionService = AuctionService.getInstance();

        // Daemon thread giúp app thoát sạch khi server dừng.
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

    public void start() {

        executor.scheduleAtFixedRate(this::tick, 5, 30, TimeUnit.SECONDS);
        System.out.println("[Scheduler] Đã khởi động — kiểm tra phiên mỗi 30 giây.");
    }

    private void tick() {
        try {

            // Chỉ kiểm tra phiên đang hoạt động để giảm truy vấn không cần thiết.
            List<Auction> active = auctionRepo.findActive();
            LocalDateTime now    = LocalDateTime.now();
            int closed = 0;

            for (Auction dbAuction : active) {

                if (dbAuction.getStatus() != AuctionStatus.RUNNING) continue;

                if (dbAuction.getEndTime() == null) continue;

                if (now.isAfter(dbAuction.getEndTime())) {

                    try {
                        auctionService.finishAuction(dbAuction.getId());

                    } catch (Exception e) {

                        // Fallback giữ DB nhất quán nếu service/cache gặp lỗi.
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

            System.err.println("[Scheduler] Lỗi khi tick: " + e.getMessage());
        }
    }

    public void stop() {
        executor.shutdown();
    }
}
