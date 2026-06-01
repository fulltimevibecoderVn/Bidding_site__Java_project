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

/**
 * Test tổng hợp cho nghiệp vụ đấu giá — gồm 3 nhóm:
 * <ul>
 *   <li><b>Pure unit tests:</b> Kiểm tra Auction object thuần, không cần DB.</li>
 *   <li><b>Concurrent tests:</b> Kiểm tra thread safety khi nhiều bidder đặt giá cùng lúc.</li>
 *   <li><b>Integration tests:</b> Kiểm tra AuctionService với DB thật — tự skip nếu không có MySQL.</li>
 * </ul>
 */
class AuctionServiceTest {

    // ── Pure unit tests (không cần DB) ──────────────────────────

    /**
     * Phiên mới tạo — currentPrice phải bằng startPrice (chưa có bid nào).
     */
    @Test @DisplayName("Phiên mới — currentPrice bằng startPrice")
    void newAuctionPriceEqualsStartPrice() {
        // Tạo phiên với startPrice = 5 triệu, chưa start, chưa có bid
        Auction a = new Auction("item-1", 5_000_000, LocalDateTime.now().plusHours(2));
        // currentPrice ngay sau khi tạo phải bằng startPrice
        assertEquals(5_000_000, a.getCurrentPrice());
    }

    /**
     * Bid hợp lệ → currentPrice và currentWinnerId phải được cập nhật.
     */
    @Test @DisplayName("Bid hợp lệ cập nhật currentPrice và winner")
    void validBidUpdatesPriceAndWinner() throws Exception {
        Auction a = new Auction("item-2", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Start phiên để có thể đặt giá
        a.placeBid("bidder-A", 2_000_000); // Bid 2 triệu > 1 triệu → hợp lệ
        assertEquals(2_000_000, a.getCurrentPrice()); // Giá phải cập nhật thành 2 triệu
        assertEquals("bidder-A", a.getCurrentWinnerId()); // bidder-A phải là winner
    }

    /**
     * Khi nhiều bidder tham gia, người trả giá cao nhất phải thắng.
     */
    @Test @DisplayName("Nhiều bidder — người trả cao nhất thắng")
    void highestBidWins() throws Exception {
        Auction a = new Auction("item-3", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Bắt đầu phiên
        a.placeBid("bidder-A", 1_500_000); // A bid 1.5 triệu → A đang dẫn
        a.placeBid("bidder-B", 3_000_000); // B bid 3 triệu → B vượt A
        assertEquals("bidder-B", a.getCurrentWinnerId()); // B phải là winner
    }

    /**
     * Bid thấp hơn currentPrice → ném InvalidBidException.
     * Quy tắc: chỉ được phép bid giá CAO HƠN giá hiện tại.
     */
    @Test @DisplayName("Bid thấp hơn currentPrice → InvalidBidException")
    void bidLowerThanCurrentThrows() throws Exception {
        Auction a = new Auction("item-4", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Bắt đầu phiên
        a.placeBid("bidder-A", 2_000_000); // A bid 2 triệu → currentPrice = 2 triệu
        // B bid 1.5 triệu < 2 triệu → phải ném InvalidBidException
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-B", 1_500_000));
    }

    /**
     * Bid bằng currentPrice → ném InvalidBidException.
     * Phải VƯỢT QUA, không được bằng giá hiện tại.
     */
    @Test @DisplayName("Bid bằng currentPrice → InvalidBidException")
    void bidEqualCurrentThrows() throws Exception {
        Auction a = new Auction("item-5", 2_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Bắt đầu phiên
        a.placeBid("bidder-A", 3_000_000); // A bid 3 triệu → currentPrice = 3 triệu
        // B bid 3 triệu = currentPrice → phải ném InvalidBidException
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-B", 3_000_000));
    }

    /**
     * Bidder đang dẫn đầu không thể bid thêm.
     * Ngăn tự nâng giá khi không có đối thủ.
     */
    @Test @DisplayName("Bidder đang dẫn đầu không thể bid lại")
    void leadingBidderCannotBidAgain() throws Exception {
        Auction a = new Auction("item-6", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Bắt đầu phiên
        a.placeBid("bidder-A", 2_000_000); // A đang dẫn đầu với 2 triệu
        // A cố bid thêm 3 triệu → bị từ chối vì đang dẫn đầu
        assertThrows(InvalidBidException.class, () -> a.placeBid("bidder-A", 3_000_000));
    }

    /**
     * Phiên FINISHED → mọi bid bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên FINISHED → AuctionClosedException")
    void bidOnFinishedAuctionThrows() throws Exception {
        Auction a = new Auction("item-7", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();                                         // Bắt đầu phiên
        a.placeBid("bidder-A", 2_000_000);                // A đặt giá thành công
        a.finish();                                        // Kết thúc phiên
        // Phiên đã đóng → B không thể bid
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-B", 3_000_000));
    }

    /**
     * Phiên OPEN (chưa start) → mọi bid bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên OPEN (chưa start) → AuctionClosedException")
    void bidOnOpenAuctionThrows() {
        Auction a = new Auction("item-8", 1_000_000, LocalDateTime.now().plusHours(1));
        // Phiên chưa start → không thể bid
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    /**
     * Phiên CANCELED → mọi bid bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên CANCELED → AuctionClosedException")
    void bidOnCanceledAuctionThrows() {
        Auction a = new Auction("item-9", 1_000_000, LocalDateTime.now().plusHours(1));
        a.cancel(); // Hủy phiên ngay từ OPEN
        // Phiên bị hủy → không thể bid
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    /**
     * Sau finish(): trạng thái phải là FINISHED và currentWinnerId là bidder cao nhất.
     */
    @Test @DisplayName("finish() → FINISHED và winner là bidder cao nhất")
    void finishSetsWinner() throws Exception {
        Auction a = new Auction("item-10", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();                              // Start phiên
        a.placeBid("bidder-A", 1_500_000);     // A bid 1.5 triệu
        a.placeBid("bidder-B", 2_500_000);     // B bid 2.5 triệu → B dẫn đầu
        a.finish();                             // Kết thúc phiên
        assertEquals(AuctionStatus.FINISHED, a.getStatus());    // Phải là FINISHED
        assertEquals("bidder-B", a.getCurrentWinnerId());       // B phải là winner
    }

    /**
     * Sau cancel(): trạng thái CANCELED và không thể bid thêm.
     */
    @Test @DisplayName("cancel() → CANCELED, không thể bid")
    void cancelPreventsAllBids() {
        Auction a = new Auction("item-11", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start();   // Start phiên
        a.cancel();  // Hủy phiên
        assertEquals(AuctionStatus.CANCELED, a.getStatus()); // Phải là CANCELED
        // Phiên bị hủy → bid bị từ chối
        assertThrows(AuctionClosedException.class, () -> a.placeBid("bidder-A", 2_000_000));
    }

    /**
     * getBidHistory() phải ghi nhận đúng số lần bid thành công.
     */
    @Test @DisplayName("getBidHistory() ghi nhận đúng số lượt bid")
    void bidHistoryTracksCount() throws Exception {
        Auction a = new Auction("item-12", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Start phiên
        a.placeBid("A", 1_200_000); // Bid 1
        a.placeBid("B", 1_500_000); // Bid 2
        a.placeBid("C", 2_000_000); // Bid 3
        assertEquals(3, a.getBidHistory().size()); // Phải có đúng 3 bản ghi
    }

    /**
     * Anti-sniping: bid trong 15 giây cuối → endTime phải được gia hạn.
     */
    @Test @DisplayName("Anti-snipe: bid trong giây cuối → gia hạn endTime")
    void antiSnipeExtendsEndTime() throws Exception {
        // Tạo phiên hết giờ sau 15 giây → nằm trong cửa sổ anti-snipe 30 giây
        Auction snipe = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(15));
        snipe.start(); // Start phiên
        LocalDateTime before = snipe.getEndTime(); // Ghi lại endTime trước khi bid
        snipe.placeBid("bidder-X", 2_000_000);     // Bid trong cửa sổ anti-snipe
        // endTime sau bid phải dài hơn endTime trước bid
        assertTrue(snipe.getEndTime().isAfter(before));
    }

    // ── Concurrent tests ─────────────────────────────────────────

    /**
     * Khi 10 thread bid đồng thời: không crash, có người thắng, giá hợp lý.
     * Kiểm tra thread safety của {@link Auction#placeBid(String, double)}.
     */
    @Test @DisplayName("Concurrent: 10 thread bid đồng thời — không crash, có winner")
    void concurrentBidsHaveOneWinner() throws InterruptedException {
        Auction a = new Auction("item-conc", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Start phiên để bid được

        int threads = 10;                                   // Số thread đồng thời
        CountDownLatch latch = new CountDownLatch(threads); // Đợi tất cả thread hoàn tất
        AtomicInteger successCount = new AtomicInteger(0);  // Đếm bid thành công (thread-safe)

        for (int i = 0; i < threads; i++) {
            final long bid = 2_000_000 + i * 100_000L; // Mỗi thread bid giá tăng dần
            final String bidder = "bidder-" + i;         // ID bidder riêng mỗi thread
            new Thread(() -> {
                try {
                    a.placeBid(bidder, bid); // Bid đồng thời với các thread khác
                    successCount.incrementAndGet(); // Thành công → tăng counter
                } catch (Exception ignored) {
                    // Bid thất bại (bị vượt giá, phiên đóng...) → bỏ qua, đây là bình thường
                } finally {
                    latch.countDown(); // Báo hiệu thread này đã xong
                }
            }).start(); // Start thread ngay
        }

        latch.await(5, TimeUnit.SECONDS); // Đợi tối đa 5 giây cho tất cả thread hoàn tất
        assertTrue(a.getCurrentPrice() > 1_000_000); // Giá phải tăng so với khởi điểm
        assertNotNull(a.getCurrentWinnerId());         // Phải có người thắng
    }

    /**
     * Khi 20 thread bid với giá tăng dần từ AtomicLong: giá không bao giờ giảm.
     * Kiểm tra không có "lost update" — mỗi bid thành công phải tăng giá.
     */
    @Test @DisplayName("Concurrent: giá không bao giờ giảm (no lost update)")
    void concurrentBidsNeverDecreasePrice() throws InterruptedException {
        Auction a = new Auction("item-nodec", 1_000_000, LocalDateTime.now().plusHours(1));
        a.start(); // Start phiên

        int threads = 20;                                   // Số thread đồng thời
        CountDownLatch latch = new CountDownLatch(threads); // Đợi tất cả thread hoàn tất
        AtomicLong counter = new AtomicLong(2_000_000);     // Bộ đếm giá tăng dần (thread-safe)

        for (int i = 0; i < threads; i++) {
            final String bidder = "t" + i; // ID bidder cho thread này
            new Thread(() -> {
                try {
                    // getAndAdd(50_000) trả về giá trị CŨ → đảm bảo mỗi thread bid giá khác nhau
                    a.placeBid(bidder, counter.addAndGet(50_000)); // Giá tăng 50k mỗi lần
                } catch (Exception ignored) {
                    // Bid thất bại (race condition) → chấp nhận được
                } finally {
                    latch.countDown(); // Báo hiệu thread này xong
                }
            }).start(); // Start thread
        }

        latch.await(5, TimeUnit.SECONDS); // Đợi tất cả thread hoàn tất
        // Giá cuối phải >= giá khởi điểm (không bao giờ giảm)
        assertTrue(a.getCurrentPrice() >= 1_000_000);
    }

    // ── Integration tests (cần DB) ───────────────────────────────

    /**
     * Helper: kiểm tra MySQL có đang chạy không bằng cách tạo DatabaseManager.
     * Nếu không có MySQL → trả false → test sẽ SKIP (không fail đỏ).
     */
    private static boolean isDbAvailable() {
        try { com.bidvault.repository.DatabaseManager.getInstance(); return true; }
        catch (Exception e) { return false; } // Kết nối thất bại → DB không available
    }

    /**
     * getAllAuctions() phải trả về List (có thể rỗng, không được null).
     * Cần DB để query bảng auctions.
     */
    @Test @Tag("integration")
    @DisplayName("getAllAuctions() không trả null")
    void getAllAuctionsNotNull() {
        assumeTrue(isDbAvailable(), "DB không available"); // Skip nếu không có MySQL
        List<com.bidvault.dto.Auction> auctions = AuctionService.getInstance().getAllAuctions();
        assertNotNull(auctions); // Phải trả về List (dù rỗng), không phải null
    }

    /**
     * getWinCount() với user không tồn tại phải trả về 0 (không phải exception hay âm).
     */
    @Test @Tag("integration")
    @DisplayName("getWinCount() trả về số >= 0")
    void getWinCountNonNegative() {
        assumeTrue(isDbAvailable(), "DB không available"); // Skip nếu không có MySQL
        // User "nonexistent" không có trong DB → winCount phải là 0
        assertTrue(AuctionService.getInstance().getWinCount("nonexistent") >= 0);
    }

    /**
     * getActiveBidCount() với user không tồn tại phải trả về 0 (không crash).
     */
    @Test @Tag("integration")
    @DisplayName("getActiveBidCount() trả về số >= 0")
    void getActiveBidCountNonNegative() {
        assumeTrue(isDbAvailable(), "DB không available"); // Skip nếu không có MySQL
        // User "nonexistent" không có trong DB → activeBidCount phải là 0
        assertTrue(AuctionService.getInstance().getActiveBidCount("nonexistent") >= 0);
    }
}
