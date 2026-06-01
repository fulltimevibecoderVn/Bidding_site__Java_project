package com.bidvault;

import com.bidvault.domain.auction.*;
import com.bidvault.exception.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cốt lõi cho {@link Auction} — bao gồm vòng đời trạng thái,
 * quy tắc đặt giá, anti-snipe và Observer Pattern.
 *
 * <p>Không cần database — chạy hoàn toàn in-memory, nhanh và độc lập.</p>
 */
class AuctionCoreTest {

    /** Phiên đấu giá dùng chung — khởi tạo lại trước mỗi test bởi setUp(). */
    private Auction auction;

    /**
     * Tạo phiên đấu giá mới trước mỗi test (trạng thái OPEN, chưa start).
     * Không gọi start() để các test trạng thái có thể kiểm tra OPEN → RUNNING.
     */
    @BeforeEach
    void setUp() {
        // Tạo phiên với item-001, giá 1 triệu, kết thúc sau 1 giờ
        auction = new Auction("item-001", 1_000_000, LocalDateTime.now().plusHours(1));
        // KHÔNG gọi start() ở đây — mỗi test tự quyết định khi nào start
    }

    // ── Kiểm tra vòng đời trạng thái ─────────────────────────────

    /**
     * Phiên mới tạo chưa start → trạng thái phải là OPEN.
     */
    @Test @DisplayName("Phiên mới tạo → OPEN")
    void newAuctionIsOpen() {
        assertEquals(AuctionStatus.OPEN, auction.getStatus()); // Constructor không tự start
    }

    /**
     * Sau khi start() → trạng thái chuyển OPEN → RUNNING.
     */
    @Test @DisplayName("start() → RUNNING")
    void startChangesToRunning() {
        auction.start(); // Bắt đầu phiên
        assertEquals(AuctionStatus.RUNNING, auction.getStatus()); // Phải là RUNNING
    }

    /**
     * Sau start() rồi finish() → trạng thái chuyển RUNNING → FINISHED.
     */
    @Test @DisplayName("finish() sau start() → FINISHED")
    void finishAfterStart() {
        auction.start(); auction.finish(); // Start rồi kết thúc ngay
        assertEquals(AuctionStatus.FINISHED, auction.getStatus()); // Phải là FINISHED
    }

    /**
     * Sau start() rồi cancel() → trạng thái chuyển RUNNING → CANCELED.
     */
    @Test @DisplayName("cancel() → CANCELED")
    void cancelChangesToCanceled() {
        auction.start(); auction.cancel(); // Start rồi hủy
        assertEquals(AuctionStatus.CANCELED, auction.getStatus()); // Phải là CANCELED
    }

    /**
     * Phiên đã FINISHED không thể start() lại — trạng thái giữ nguyên FINISHED.
     * Đảm bảo không cho "hồi sinh" phiên đã kết thúc.
     */
    @Test @DisplayName("Không thể start() khi đã FINISHED")
    void cannotStartAfterFinished() {
        auction.start(); auction.finish(); auction.start(); // Thử start lần 2 sau khi finish
        // Trạng thái phải vẫn là FINISHED — start() lần 2 bị bỏ qua
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    // ── Kiểm tra đặt giá hợp lệ ──────────────────────────────────

    /**
     * Bid cao hơn giá hiện tại → được chấp nhận, currentPrice và winner cập nhật.
     */
    @Test @DisplayName("Bid cao hơn giá hiện tại → thành công")
    void validBidSucceeds() throws Exception {
        auction.start(); // Start phiên trước khi bid
        assertTrue(auction.placeBid("b1", 1_500_000)); // 1.5 triệu > 1 triệu → phải thành công
        assertEquals(1_500_000, auction.getCurrentPrice()); // Giá phải cập nhật
        assertEquals("b1", auction.getCurrentWinnerId());    // b1 phải là người thắng
    }

    /**
     * Nhiều bid tăng dần từ nhiều bidder → giá cuối là bid cao nhất, winner đúng.
     */
    @Test @DisplayName("Nhiều bid liên tiếp tăng dần → giá tăng theo")
    void multipleBidsIncreasesPrice() throws Exception {
        auction.start(); // Start phiên
        auction.placeBid("b1", 1_500_000); // Bid 1: b1 với 1.5 triệu
        auction.placeBid("b2", 2_000_000); // Bid 2: b2 vượt b1 với 2 triệu
        auction.placeBid("b3", 3_000_000); // Bid 3: b3 vượt tất cả với 3 triệu
        assertEquals(3_000_000, auction.getCurrentPrice()); // Giá cuối phải là 3 triệu
        assertEquals("b3", auction.getCurrentWinnerId());    // b3 phải là người thắng
    }

    /**
     * Mỗi bid thành công phải được ghi vào lịch sử — đếm số phần tử chính xác.
     */
    @Test @DisplayName("bidHistory ghi nhận đúng số lượt bid")
    void bidHistoryTracked() throws Exception {
        auction.start(); // Start phiên
        auction.placeBid("b1", 1_500_000); // Bid 1
        auction.placeBid("b2", 2_000_000); // Bid 2
        assertEquals(2, auction.getBidHistory().size()); // Phải có đúng 2 bản ghi
    }

    // ── Kiểm tra đặt giá không hợp lệ ───────────────────────────

    /**
     * Bid thấp hơn giá hiện tại (500k < 1 triệu) → ném InvalidBidException.
     */
    @Test @DisplayName("Bid thấp hơn giá hiện tại → InvalidBidException")
    void bidBelowCurrentPriceThrows() {
        auction.start(); // Start phiên
        // 500k < 1 triệu (giá khởi điểm) → phải bị từ chối
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 500_000));
    }

    /**
     * Bid bằng giá hiện tại (1 triệu = 1 triệu) → ném InvalidBidException.
     * Phải VƯỢT QUA, không phải bằng giá hiện tại.
     */
    @Test @DisplayName("Bid bằng giá hiện tại → InvalidBidException")
    void bidEqualCurrentPriceThrows() {
        auction.start(); // Start phiên
        // 1 triệu = giá khởi điểm → phải bị từ chối (không được bằng)
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 1_000_000));
    }

    /**
     * Người đang dẫn đầu (b1 với 1.5 triệu) không thể tự bid thêm.
     * Ngăn hành vi gian lận tự nâng giá.
     */
    @Test @DisplayName("Người đang dẫn đầu bid lại → InvalidBidException")
    void leadingBidderCannotRebid() throws Exception {
        auction.start(); // Start phiên
        auction.placeBid("b1", 1_500_000); // b1 đang dẫn đầu
        // b1 cố bid thêm 2 triệu → bị từ chối vì đang dẫn đầu
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 2_000_000));
    }

    /**
     * Phiên đã FINISHED → mọi bid đều bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên FINISHED → AuctionClosedException")
    void bidOnFinishedAuctionThrows() throws Exception {
        auction.start(); auction.finish(); // Start rồi kết thúc
        // Phiên đã đóng → không thể đặt giá
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    /**
     * Phiên đã CANCELED → mọi bid đều bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên CANCELED → AuctionClosedException")
    void bidOnCanceledAuctionThrows() {
        auction.cancel(); // Hủy phiên (từ trạng thái OPEN)
        // Phiên bị hủy → không thể đặt giá
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    /**
     * Phiên chưa start (OPEN) → mọi bid đều bị từ chối với AuctionClosedException.
     */
    @Test @DisplayName("Bid khi phiên chưa start (OPEN) → AuctionClosedException")
    void bidOnOpenAuctionThrows() {
        // auction vẫn ở OPEN (setUp() không gọi start())
        // Phiên chưa mở → không thể đặt giá
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    // ── Kiểm tra Anti-Sniping ─────────────────────────────────────

    /**
     * Bid trong 30 giây cuối → endTime được gia hạn để người khác kịp phản ứng.
     * Cơ chế Anti-Sniping ngăn chiến thuật "snipe" phút chót.
     */
    @Test @DisplayName("Bid trong 30s cuối → endTime được gia hạn")
    void antiSnipingExtendsEndTime() throws Exception {
        // plusSeconds(10) đảm bảo nằm trong ANTI_SNIPE_WINDOW_SECONDS=30
        // Tạo phiên sắp hết giờ (10 giây nữa)
        Auction snipe = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(10));
        snipe.start(); // Start phiên
        LocalDateTime before = snipe.getEndTime(); // Lưu endTime gốc trước khi bid
        snipe.placeBid("b1", 1_500_000);           // Bid trong 30 giây cuối → trigger anti-snipe
        // endTime phải bị đẩy lùi (lớn hơn) sau khi anti-snipe kích hoạt
        assertTrue(snipe.getEndTime().isAfter(before), "Anti-snipe phải gia hạn endTime");
    }

    // ── Kiểm tra Observer Pattern ─────────────────────────────────

    /**
     * Observer đăng ký phải nhận được thông báo khi có bid mới.
     * Kiểm tra Observer Pattern hoạt động đúng — onBidPlaced() được gọi.
     */
    @Test @DisplayName("Observer được notify khi có bid mới")
    void observerNotifiedOnBid() throws Exception {
        auction.start(); // Start phiên
        boolean[] notified = {false}; // Mảng 1 phần tử để dùng trong lambda (effectively final)
        // Đăng ký observer ẩn danh theo dõi sự kiện bid
        auction.addObserver(new AuctionObserver() {
            public void onBidPlaced(BidEvent e)                              { notified[0] = true; } // Đánh dấu khi bid xảy ra
            public void onAuctionStatusChanged(Auction a, AuctionStatus s)   {} // Không dùng trong test này
            public void onAuctionExtended(Auction a, int sec)                {} // Không dùng trong test này
        });
        auction.placeBid("b1", 1_500_000); // Thực hiện bid → observer phải được gọi
        // Sau bid, observer phải đã nhận thông báo
        assertTrue(notified[0]);
    }

    /**
     * Observer nhận được BidEvent với thông tin chính xác: bidderId và newPrice.
     * Kiểm tra dữ liệu trong BidEvent truyền cho observer là đúng.
     */
    @Test @DisplayName("Observer nhận đúng thông tin bid")
    void observerReceivesCorrectBidInfo() throws Exception {
        auction.start(); // Start phiên
        BidEvent[] received = {null}; // Mảng để lưu BidEvent nhận được từ observer
        // Đăng ký observer lưu lại BidEvent nhận được
        auction.addObserver(new AuctionObserver() {
            public void onBidPlaced(BidEvent e)                              { received[0] = e; } // Lưu event
            public void onAuctionStatusChanged(Auction a, AuctionStatus s)   {}
            public void onAuctionExtended(Auction a, int sec)                {}
        });
        auction.placeBid("b1", 2_000_000); // Bid 2 triệu → observer nhận BidEvent
        assertNotNull(received[0]);                                               // Phải nhận được event
        assertEquals("b1", received[0].getTransaction().getBidderId());           // bidderId phải là b1
        assertEquals(2_000_000, received[0].getNewPrice(), 0.01);                 // Giá mới phải là 2 triệu
    }
}
