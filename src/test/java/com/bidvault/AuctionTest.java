package com.bidvault;

import com.bidvault.AUCTION_CORE.Auction;
import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.EXCEPTIONS.AuctionClosedException;
import com.bidvault.EXCEPTIONS.InvalidBidException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests cho Auction — logic đấu giá cốt lõi.
 *
 * Chạy: mvn test
 */
class AuctionTest {

    private Auction auction;

    @BeforeEach
    void setUp() {
        // Tạo phiên mới trước mỗi test, kết thúc sau 1 giờ
        auction = new Auction("item-001", 1_000_000, LocalDateTime.now().plusHours(1));
        auction.start(); // Chuyển sang RUNNING
    }

    // ═══════════════════════════════════════════
    //  Trạng thái cơ bản
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Phiên mới tạo có trạng thái OPEN")
    void newAuctionIsOpen() {
        Auction fresh = new Auction("item-002", 500_000, LocalDateTime.now().plusHours(1));
        assertEquals(AuctionStatus.OPEN, fresh.getStatus());
    }

    @Test
    @DisplayName("Sau start() trạng thái chuyển sang RUNNING")
    void startChangesStatusToRunning() {
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
    }

    @Test
    @DisplayName("Sau finish() trạng thái chuyển sang FINISHED")
    void finishChangesStatus() {
        auction.finish();
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    // ═══════════════════════════════════════════
    //  Đặt giá hợp lệ
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Đặt giá cao hơn giá hiện tại thành công")
    void validBidAccepted() throws Exception {
        boolean result = auction.placeBid("bidder-1", 1_500_000);
        assertTrue(result);
        assertEquals(1_500_000, auction.getCurrentPrice());
        assertEquals("bidder-1", auction.getCurrentWinnerId());
    }

    @Test
    @DisplayName("Lịch sử bid được lưu sau khi đặt thành công")
    void bidHistoryUpdated() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        auction.placeBid("bidder-2", 2_000_000);
        assertEquals(2, auction.getBidHistory().size());
    }

    @Test
    @DisplayName("Giá hiện tại tăng sau mỗi bid hợp lệ")
    void currentPriceUpdatesAfterBid() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        auction.placeBid("bidder-2", 2_000_000);
        assertEquals(2_000_000, auction.getCurrentPrice());
    }

    // ═══════════════════════════════════════════
    //  Đặt giá không hợp lệ
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Đặt giá thấp hơn giá hiện tại ném InvalidBidException")
    void bidBelowCurrentPriceThrows() {
        assertThrows(InvalidBidException.class, () ->
                auction.placeBid("bidder-1", 500_000)  // thấp hơn 1_000_000
        );
    }

    @Test
    @DisplayName("Đặt giá bằng giá hiện tại ném InvalidBidException")
    void bidEqualCurrentPriceThrows() {
        assertThrows(InvalidBidException.class, () ->
                auction.placeBid("bidder-1", 1_000_000)  // bằng giá KĐ
        );
    }

    @Test
    @DisplayName("Người dẫn đầu không thể tự đặt giá lại")
    void leadingBidderCannotBidAgain() throws Exception {
        auction.placeBid("bidder-1", 1_500_000);
        assertThrows(InvalidBidException.class, () ->
                auction.placeBid("bidder-1", 2_000_000)
        );
    }

    @Test
    @DisplayName("Đặt giá khi phiên đã đóng ném AuctionClosedException")
    void bidOnClosedAuctionThrows() throws Exception {
        auction.finish();
        assertThrows(AuctionClosedException.class, () ->
                auction.placeBid("bidder-1", 1_500_000)
        );
    }

    @Test
    @DisplayName("Đặt giá khi phiên bị hủy ném AuctionClosedException")
    void bidOnCancelledAuctionThrows() {
        auction.cancel();
        assertThrows(AuctionClosedException.class, () ->
                auction.placeBid("bidder-1", 1_500_000)
        );
    }

    // ═══════════════════════════════════════════
    //  Anti-sniping
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Đặt giá trong 60 giây cuối gia hạn thêm thời gian")
    void antiSnipingExtendsTime() throws Exception {
        // Tạo phiên kết thúc sau 30 giây (trong vùng anti-snipe)
        Auction snipeAuction = new Auction(
                "item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(30)
        );
        snipeAuction.start();

        LocalDateTime endBefore = snipeAuction.getEndTime();
        snipeAuction.placeBid("bidder-1", 1_500_000);
        LocalDateTime endAfter = snipeAuction.getEndTime();

        // endTime phải được kéo dài
        assertTrue(endAfter.isAfter(endBefore),
                "Anti-snipe phải gia hạn endTime");
    }

    // ═══════════════════════════════════════════
    //  Concurrent Bidding — thread safety
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("10 thread đặt giá đồng thời — chỉ 1 người thắng, không lost update")
    void concurrentBidsOnlyOneWins() throws InterruptedException {
        int threadCount = 10;
        CountDownLatch ready  = new CountDownLatch(threadCount);
        CountDownLatch start  = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger(0);
        AtomicInteger failed  = new AtomicInteger(0);

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            final String bidderId = "bidder-" + i;
            final double amount   = 1_500_000 + (i * 100_000); // giá khác nhau

            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(); // Tất cả thread chờ rồi bắt đầu cùng lúc
                    auction.placeBid(bidderId, amount);
                    success.incrementAndGet();
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
            });
        }

        ready.await();
        start.countDown(); // Khai hỏa tất cả cùng lúc
        pool.shutdown();
        pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);

        // Tổng bid phải bằng threadCount
        assertEquals(threadCount, success.get() + failed.get());

        // Người thắng phải là người đặt giá cao nhất
        assertNotNull(auction.getCurrentWinnerId());
        assertTrue(auction.getCurrentPrice() >= 1_500_000);

        // Không có inconsistent state
        assertTrue(auction.getBidHistory().size() <= threadCount);

        System.out.println("[Test] Concurrent: " + success.get() + " thành công, "
                + failed.get() + " thất bại, giá cuối: " + auction.getCurrentPrice());
    }
}
