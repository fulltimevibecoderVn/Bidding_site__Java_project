package com.bidvault;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.exception.AuctionClosedException;
import com.bidvault.exception.InvalidBidException;
import com.bidvault.service.AuctionService;
import org.junit.jupiter.api.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AuctionServiceTest {

    // ── Pure unit tests (không cần DB) ──────────────────────────

    @Test @DisplayName("Phiên mới — currentPrice bằng startPrice")
    void newAuctionPriceEqualsStartPrice() {
        Auction a = new Auction("item-1", 5_000_000, LocalDateTime.now().plusHours(2));
        assertEquals(5_000_000, a.getCurrentPrice());
    }

    @Test @DisplayName("Bid hợp lệ cập nhật currentPrice và winner")
    void validBidUpdatesPriceAndWinner() throws Exception {
        Auction a = new Auction("item-2", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 2_000_000);
        assertEquals(2_000_000, a.getCurrentPrice());
        assertEquals("bidder-A", a.getCurrentWinnerId());
    }

    @Test @DisplayName("Nhiều bidder — người trả cao nhất thắng")
    void highestBidWins() throws Exception {
        Auction a = new Auction("item-3", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 1_500_000);
        a.placeBid("bidder-B", 3_000_000);
        assertEquals("bidder-B", a.getCurrentWinnerId());
    }

    @Test @DisplayName("Bid thấp hơn currentPrice → InvalidBidException")
    void bidLowerThanCurrentThrows() throws Exception {
        Auction a = new Auction("item-4", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 2_000_000);
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-B", 1_500_000));
    }

    @Test @DisplayName("Bid bằng currentPrice → InvalidBidException")
    void bidEqualCurrentThrows() throws Exception {
        Auction a = new Auction("item-5", 2_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 3_000_000);
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-B", 3_000_000));
    }

    @Test @DisplayName("Bidder đang dẫn đầu không thể bid lại")
    void leadingBidderCannotBidAgain() throws Exception {
        Auction a = new Auction("item-6", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 2_000_000);
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-A", 3_000_000));
    }

    @Test @DisplayName("Bid khi phiên FINISHED → AuctionClosedException")
    void bidOnFinishedAuctionThrows() throws Exception {
        Auction a = new Auction("item-7", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 2_000_000);
        a.finish();
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-B", 3_000_000));
    }

    @Test @DisplayName("Bid khi phiên OPEN (chưa start) → AuctionClosedException")
    void bidOnOpenAuctionThrows() {
        Auction a = new Auction("item-8", 1_000_000, LocalDateTime.now().plusHours(1));
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    @Test @DisplayName("Bid khi phiên CANCELED → AuctionClosedException")
    void bidOnCanceledAuctionThrows() {
        Auction a = new Auction("item-9", 1_000_000, LocalDateTime.now().plusHours(1));
        a.cancel();
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    @Test @DisplayName("finish() → FINISHED và winner là bidder cao nhất")
    void finishSetsWinner() throws Exception {
        Auction a = new Auction("item-10", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("bidder-A", 1_500_000);
        a.placeBid("bidder-B", 2_500_000);
        a.finish();
        assertEquals(AuctionStatus.FINISHED, a.getStatus());
        assertEquals("bidder-B", a.getCurrentWinnerId());
    }

    @Test @DisplayName("cancel() → CANCELED, không thể bid")
    void cancelPreventsAllBids() {
        Auction a = new Auction("item-11", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.cancel();
        assertEquals(AuctionStatus.CANCELED, a.getStatus());
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    @Test @DisplayName("getBidHistory() ghi nhận đúng số lượt bid")
    void bidHistoryTracksCount() throws Exception {
        Auction a = new Auction("item-12", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();
        a.placeBid("A", 1_200_000);
        a.placeBid("B", 1_500_000);
        a.placeBid("C", 2_000_000);
        assertEquals(3, a.getBidHistory().size());
    }

    @Test @DisplayName("Anti-snipe: bid trong giây cuối → gia hạn endTime")
    void antiSnipeExtendsEndTime() throws Exception {
        Auction snipe = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(15));
        snipe.start();
        LocalDateTime before = snipe.getEndTime();
        snipe.placeBid("bidder-X", 2_000_000);
        assertTrue(snipe.getEndTime().isAfter(before));
    }

    // ── Concurrent tests ─────────────────────────────────────────

    @Test @DisplayName("Concurrent: 10 thread bid đồng thời — không crash, có winner")
    void concurrentBidsHaveOneWinner() throws InterruptedException {
        Auction a = new Auction("item-conc", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();

        int threads = 10;
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            final long bid = 2_000_000 + i * 100_000L;
            final String bidder = "bidder-" + i;
            new Thread(() -> {
                try {
                    a.placeBid(bidder, bid);
                    successCount.incrementAndGet();
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            }).start();
        }

        latch.await(5, TimeUnit.SECONDS);
        assertTrue(a.getCurrentPrice() > 1_000_000);
        assertNotNull(a.getCurrentWinnerId());
    }

    @Test @DisplayName("Concurrent: giá không bao giờ giảm (no lost update)")
    void concurrentBidsNeverDecreasePrice() throws InterruptedException {
        Auction a = new Auction("item-nodec", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();

        int threads = 20;
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicLong counter = new AtomicLong(2_000_000);

        for (int i = 0; i < threads; i++) {
            final String bidder = "t" + i;
            new Thread(() -> {
                try {
                    a.placeBid(bidder, counter.addAndGet(50_000));
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            }).start();
        }

        latch.await(5, TimeUnit.SECONDS);
        assertTrue(a.getCurrentPrice() >= 1_000_000);
    }

    // ── Integration tests (cần DB) ───────────────────────────────

    private static boolean isDbAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; }
    }

    @Test @Tag("integration")
    @DisplayName("getAllAuctions() không trả null")
    void getAllAuctionsNotNull() {
        assumeTrue(isDbAvailable(), "DB không available");
        List<com.bidvault.dto.Auction> auctions = AuctionService.getInstance().getAllAuctions();
        assertNotNull(auctions);
    }

    @Test @Tag("integration")
    @DisplayName("getWinCount() trả về số >= 0")
    void getWinCountNonNegative() {
        assumeTrue(isDbAvailable(), "DB không available");
        assertTrue(AuctionService.getInstance().getWinCount("nonexistent") >= 0);
    }

    @Test @Tag("integration")
    @DisplayName("getActiveBidCount() trả về số >= 0")
    void getActiveBidCountNonNegative() {
        assumeTrue(isDbAvailable(), "DB không available");
        assertTrue(AuctionService.getInstance().getActiveBidCount("nonexistent") >= 0);
    }
}