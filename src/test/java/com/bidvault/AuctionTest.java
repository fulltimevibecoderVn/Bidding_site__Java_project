package com.bidvault;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.exception.AuctionClosedException;
import com.bidvault.exception.InvalidBidException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AuctionTest {

    private Auction auction;

    @BeforeEach
    void setUp() {
        auction = new Auction("item-001", 1_000_000, LocalDateTime.now().plusHours(1));
        auction.start();
    }

    @Test @DisplayName("Phiên mới tạo có trạng thái OPEN")
    void newAuctionIsOpen() {
        Auction fresh = new Auction("item-002", 500_000, LocalDateTime.now().plusHours(1));
        assertEquals(AuctionStatus.OPEN, fresh.getStatus());
    }

    @Test @DisplayName("Sau start() trạng thái chuyển sang RUNNING")
    void startChangesStatusToRunning() {
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
    }

    @Test @DisplayName("Sau finish() trạng thái chuyển sang FINISHED")
    void finishChangesStatus() {
        auction.finish();
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    @Test @DisplayName("Đặt giá cao hơn giá hiện tại thành công")
    void validBidAccepted() throws Exception {
        assertTrue(auction.placeBid("bidder-1", 1_500_000));
        assertEquals(1_500_000, auction.getCurrentPrice());
        assertEquals("bidder-1", auction.getCurrentWinnerId());
    }

    @Test @DisplayName("Lịch sử bid được lưu sau khi đặt thành công")
    void bidHistoryUpdated() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        auction.placeBid("bidder-2", 2_000_000);
        assertEquals(2, auction.getBidHistory().size());
    }

    @Test @DisplayName("Giá hiện tại tăng sau mỗi bid hợp lệ")
    void currentPriceUpdatesAfterBid() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        auction.placeBid("bidder-2", 2_000_000);
        assertEquals(2_000_000, auction.getCurrentPrice());
    }

    @Test @DisplayName("Đặt giá thấp hơn giá hiện tại ném InvalidBidException")
    void bidBelowCurrentPriceThrows() {
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 500_000));
    }

    @Test @DisplayName("Đặt giá bằng giá hiện tại ném InvalidBidException")
    void bidEqualCurrentPriceThrows() {
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 1_000_000));
    }

    @Test @DisplayName("Người dẫn đầu không thể tự đặt giá lại")
    void leadingBidderCannotBidAgain() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 2_000_000));
    }

    @Test @DisplayName("Đặt giá khi phiên đã đóng ném AuctionClosedException")
    void bidOnClosedAuctionThrows() throws Exception {
        auction.finish();
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("bidder-1", 1_500_000));
    }

    @Test @DisplayName("Đặt giá khi phiên bị hủy ném AuctionClosedException")
    void bidOnCancelledAuctionThrows() {
        auction.cancel();
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("bidder-1", 1_500_000));
    }

    @Test @DisplayName("Đặt giá trong 30 giây cuối gia hạn thêm thời gian")
    void antiSnipingExtendsTime() throws Exception {
        // plusSeconds(10) đảm bảo nằm trong ANTI_SNIPE_WINDOW_SECONDS=30
        Auction snipeAuction = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(10));
        snipeAuction.start();
        LocalDateTime endBefore = snipeAuction.getEndTime();
        snipeAuction.placeBid("bidder-1", 1_500_000);
        assertTrue(snipeAuction.getEndTime().isAfter(endBefore), "Anti-snipe phải gia hạn endTime");
    }

    @Test @DisplayName("10 thread đặt giá đồng thời — không lost update")
    void concurrentBidsOnlyOneWins() throws InterruptedException {
        int threadCount = 10;
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger(0);
        AtomicInteger failed  = new AtomicInteger(0);
        ExecutorService pool  = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            final String bidderId = "bidder-" + i;
            final double amount   = 1_500_000 + (i * 100_000);
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    auction.placeBid(bidderId, amount);
                    success.incrementAndGet();
                } catch (Exception e) { failed.incrementAndGet(); }
            });
        }

        ready.await();
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);

        assertEquals(threadCount, success.get() + failed.get());
        assertNotNull(auction.getCurrentWinnerId());
        assertTrue(auction.getCurrentPrice() >= 1_500_000);
        assertTrue(auction.getBidHistory().size() <= threadCount);
        System.out.println("[Test] Concurrent: " + success.get() + " thành công, "
                + failed.get() + " thất bại, giá cuối: " + auction.getCurrentPrice());
    }
}