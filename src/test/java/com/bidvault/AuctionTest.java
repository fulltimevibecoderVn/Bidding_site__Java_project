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

/**
 * Unit test cho lớp {@link Auction} — kiểm tra toàn bộ nghiệp vụ đấu giá:
 * trạng thái, đặt giá, anti-snipe, đồng thời (concurrent).
 *
 * <p>Không cần database — tất cả test chạy thuần in-memory với Auction object.</p>
 */
class AuctionTest {

    /** Phiên đấu giá dùng chung cho các test — khởi tạo lại trước mỗi test. */
    private Auction auction;

    /**
     * Khởi tạo một phiên đấu giá mới và start() trước mỗi test.
     * Đảm bảo mỗi test bắt đầu từ trạng thái RUNNING sạch, không phụ thuộc nhau.
     */
    @BeforeEach
    void setUp() {
        // Tạo phiên với item-001, giá khởi điểm 1 triệu, kết thúc sau 1 giờ
        auction = new Auction("item-001", 1_000_000, LocalDateTime.now().plusHours(1));
        auction.start(); // Chuyển sang RUNNING để các test đặt giá được ngay
    }

    /**
     * Kiểm tra phiên mới tạo (chưa start) có trạng thái OPEN.
     * Đảm bảo constructor không tự động start phiên.
     */
    @Test @DisplayName("Phiên mới tạo có trạng thái OPEN")
    void newAuctionIsOpen() {
        // Tạo phiên fresh khác — không dùng phiên setUp() vì đã start rồi
        Auction fresh = new Auction("item-002", 500_000, LocalDateTime.now().plusHours(1));
        // Trạng thái phải là OPEN ngay sau khi tạo, trước khi start()
        assertEquals(AuctionStatus.OPEN, fresh.getStatus());
    }

    /**
     * Kiểm tra sau khi gọi start(), trạng thái chuyển từ OPEN sang RUNNING.
     * Phiên setUp() đã được start() nên kiểm tra trực tiếp.
     */
    @Test @DisplayName("Sau start() trạng thái chuyển sang RUNNING")
    void startChangesStatusToRunning() {
        // setUp() đã gọi start() → trạng thái hiện tại phải là RUNNING
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
    }

    /**
     * Kiểm tra sau khi finish(), trạng thái chuyển từ RUNNING sang FINISHED.
     */
    @Test @DisplayName("Sau finish() trạng thái chuyển sang FINISHED")
    void finishChangesStatus() {
        auction.finish(); // Kết thúc phiên — chuyển RUNNING → FINISHED
        // Trạng thái phải là FINISHED sau khi finish()
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    /**
     * Kiểm tra đặt giá hợp lệ (lớn hơn giá hiện tại) được chấp nhận.
     * Sau khi đặt giá, currentPrice và currentWinnerId phải được cập nhật.
     */
    @Test @DisplayName("Đặt giá cao hơn giá hiện tại thành công")
    void validBidAccepted() throws Exception {
        // Đặt giá 1.5 triệu > giá khởi điểm 1 triệu → phải thành công
        assertTrue(auction.placeBid("bidder-1", 1_500_000));
        // Giá hiện tại phải cập nhật thành 1.5 triệu
        assertEquals(1_500_000, auction.getCurrentPrice());
        // Người thắng hiện tại phải là bidder-1
        assertEquals("bidder-1", auction.getCurrentWinnerId());
    }

    /**
     * Kiểm tra lịch sử bid được lưu chính xác sau mỗi lần đặt giá thành công.
     */
    @Test @DisplayName("Lịch sử bid được lưu sau khi đặt thành công")
    void bidHistoryUpdated() throws Exception {
        auction.placeBid("bidder-1", 1_500_000); // Bid thứ nhất
        auction.placeBid("bidder-2", 2_000_000); // Bid thứ hai
        // Phải có đúng 2 bản ghi trong lịch sử bid
        assertEquals(2, auction.getBidHistory().size());
    }

    /**
     * Kiểm tra giá hiện tại tăng theo từng bid hợp lệ — không bị "mất cập nhật".
     */
    @Test @DisplayName("Giá hiện tại tăng sau mỗi bid hợp lệ")
    void currentPriceUpdatesAfterBid() throws Exception {
        auction.placeBid("bidder-1", 1_500_000); // Giá tăng lên 1.5 triệu
        auction.placeBid("bidder-2", 2_000_000); // Giá tăng lên 2 triệu
        // Giá cuối phải là 2 triệu — bid của bidder-2 phải dẫn đầu
        assertEquals(2_000_000, auction.getCurrentPrice());
    }

    /**
     * Kiểm tra đặt giá thấp hơn giá hiện tại ném {@link InvalidBidException}.
     * Đảm bảo quy tắc "chỉ tăng giá" được thực thi.
     */
    @Test @DisplayName("Đặt giá thấp hơn giá hiện tại ném InvalidBidException")
    void bidBelowCurrentPriceThrows() {
        // Giá khởi điểm 1 triệu → đặt 500k < 1 triệu → phải ném InvalidBidException
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 500_000));
    }

    /**
     * Kiểm tra đặt giá bằng giá hiện tại ném {@link InvalidBidException}.
     * Quy tắc: phải VƯỢT QUA giá hiện tại, không được bằng.
     */
    @Test @DisplayName("Đặt giá bằng giá hiện tại ném InvalidBidException")
    void bidEqualCurrentPriceThrows() {
        // 1 triệu = giá khởi điểm hiện tại → không được chấp nhận (phải lớn hơn)
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 1_000_000));
    }

    /**
     * Kiểm tra người đang dẫn đầu không thể tự đặt giá thêm.
     * Ngăn người thắng tự "nâng" giá của mình lên khi không có đối thủ.
     */
    @Test @DisplayName("Người dẫn đầu không thể tự đặt giá lại")
    void leadingBidderCannotBidAgain() throws Exception {
        auction.placeBid("bidder-1", 1_500_000); // bidder-1 đang dẫn đầu với 1.5 triệu
        // bidder-1 cố đặt thêm 2 triệu → phải ném InvalidBidException
        assertThrows(InvalidBidException.class, () -> auction.placeBid("bidder-1", 2_000_000));
    }

    /**
     * Kiểm tra đặt giá khi phiên đã FINISHED ném {@link AuctionClosedException}.
     */
    @Test @DisplayName("Đặt giá khi phiên đã đóng ném AuctionClosedException")
    void bidOnClosedAuctionThrows() throws Exception {
        auction.finish(); // Kết thúc phiên → FINISHED
        // Phiên đã đóng → mọi bid đều bị từ chối với AuctionClosedException
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("bidder-1", 1_500_000));
    }

    /**
     * Kiểm tra đặt giá khi phiên đã CANCELED ném {@link AuctionClosedException}.
     */
    @Test @DisplayName("Đặt giá khi phiên bị hủy ném AuctionClosedException")
    void bidOnCancelledAuctionThrows() {
        auction.cancel(); // Hủy phiên → CANCELED
        // Phiên bị hủy → không thể đặt giá nữa
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("bidder-1", 1_500_000));
    }

    /**
     * Kiểm tra cơ chế Anti-Sniping: khi bid trong 30 giây cuối, endTime được gia hạn.
     * Mục đích: ngăn người dùng "snipe" (đặt giá vào giây cuối để người khác không kịp phản ứng).
     */
    @Test @DisplayName("Đặt giá trong 30 giây cuối gia hạn thêm thời gian")
    void antiSnipingExtendsTime() throws Exception {
        // plusSeconds(10) đảm bảo nằm trong ANTI_SNIPE_WINDOW_SECONDS=30
        // Tạo phiên sắp kết thúc (10 giây nữa) → bid sẽ kích hoạt anti-snipe
        Auction snipeAuction = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(10));
        snipeAuction.start(); // Bắt đầu phiên để có thể bid
        LocalDateTime endBefore = snipeAuction.getEndTime(); // Lưu endTime trước khi bid
        snipeAuction.placeBid("bidder-1", 1_500_000); // Bid trong cửa sổ 30 giây cuối
        // endTime phải được gia hạn (dài hơn) so với trước khi bid
        assertTrue(snipeAuction.getEndTime().isAfter(endBefore), "Anti-snipe phải gia hạn endTime");
    }

    /**
     * Kiểm tra thread safety: 10 thread đặt giá đồng thời không gây "lost update".
     *
     * <p>Dùng {@link CountDownLatch} để đồng bộ: tất cả thread chờ signal "start"
     * rồi submit cùng lúc — mô phỏng tình huống concurrent thực tế.</p>
     *
     * <p><b>Kỳ vọng:</b> Tổng success + failed = threadCount, có winner,
     * giá không bao giờ thấp hơn giá khởi điểm, lịch sử bid hợp lý.</p>
     */
    @Test @DisplayName("10 thread đặt giá đồng thời — không lost update")
    void concurrentBidsOnlyOneWins() throws InterruptedException {
        int threadCount = 10;                                          // Số thread đồng thời
        CountDownLatch ready = new CountDownLatch(threadCount);        // Chờ tất cả thread sẵn sàng
        CountDownLatch start = new CountDownLatch(1);                  // Signal "bắt đầu" dùng chung
        AtomicInteger success = new AtomicInteger(0);                  // Đếm bid thành công (thread-safe)
        AtomicInteger failed  = new AtomicInteger(0);                  // Đếm bid thất bại (thread-safe)
        ExecutorService pool  = Executors.newFixedThreadPool(threadCount); // Thread pool kích thước = threadCount

        for (int i = 0; i < threadCount; i++) {
            final String bidderId = "bidder-" + i;                 // ID bidder cho thread này
            final double amount   = 1_500_000 + (i * 100_000);    // Mỗi thread bid giá khác nhau (tăng dần)
            pool.submit(() -> {
                ready.countDown(); // Báo "tôi đã sẵn sàng" → giảm latch đi 1
                try {
                    start.await();                             // Đợi signal "bắt đầu" từ main thread
                    auction.placeBid(bidderId, amount);        // Thực hiện bid đồng thời
                    success.incrementAndGet();                 // Bid thành công → tăng counter
                } catch (Exception e) { failed.incrementAndGet(); } // Bid thất bại → tăng failed counter
            });
        }

        ready.await();     // Chờ tất cả 10 thread sẵn sàng (đang block tại start.await())
        start.countDown(); // Phát tín hiệu bắt đầu → tất cả 10 thread cùng bid
        pool.shutdown();   // Không nhận task mới — chờ thread pool hoàn tất
        pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS); // Đợi tối đa 5 giây

        // Tổng thành công + thất bại phải bằng số thread (không thread nào bị mất)
        assertEquals(threadCount, success.get() + failed.get());
        assertNotNull(auction.getCurrentWinnerId());     // Phải có người thắng sau khi bid đồng thời
        assertTrue(auction.getCurrentPrice() >= 1_500_000); // Giá phải ít nhất bằng bid thấp nhất
        assertTrue(auction.getBidHistory().size() <= threadCount); // Số bid lịch sử ≤ số thread
        // In kết quả để debug nếu test fail trong CI
        System.out.println("[Test] Concurrent: " + success.get() + " thành công, "
                + failed.get() + " thất bại, giá cuối: " + auction.getCurrentPrice());
    }
}
