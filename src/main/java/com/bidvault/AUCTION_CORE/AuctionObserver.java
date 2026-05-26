package com.bidvault.AUCTION_CORE;

/**
 * Interface AuctionObserver — định nghĩa hợp đồng (contract) cho Observer Pattern.
 *
 * <p>Đây là thành phần cốt lõi của <b>Observer Pattern</b> trong hệ thống đấu giá.
 * Bất kỳ đối tượng nào muốn nhận thông báo khi có sự kiện trong phiên đấu giá
 * đều phải {@code implement} interface này.</p>
 *
 * <p>Các đối tượng thường implement interface này:</p>
 * <ul>
 *   <li>{@code AuctionDetailViewController} – cập nhật giao diện JavaFX realtime</li>
 *   <li>{@code ClientMessageListener} – chuyển tiếp sự kiện từ Server về Client</li>
 *   <li>{@code AuctionManager} – xử lý Auto-Bid khi có giá mới</li>
 * </ul>
 *
 * <p>Luồng hoạt động:</p>
 * <pre>
 *   Bidder đặt giá
 *     → Auction.placeBid()
 *       → Auction.notifyObservers(event)
 *         → Observer.onBidPlaced(event)  ← mỗi observer nhận thông báo
 * </pre>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see BidEvent
 */
public interface AuctionObserver {

    /**
     * Được gọi khi có một lần đặt giá hợp lệ mới trong phiên đấu giá.
     *
     * <p>Observer nhận đầy đủ thông tin về sự kiện qua {@link BidEvent}:
     * giá cũ, giá mới, ai đặt, lúc nào.</p>
     *
     * <p>Lưu ý: phương thức này có thể được gọi từ nhiều thread khác nhau
     * (do concurrent bidding), vì vậy implementation phải thread-safe nếu
     * có truy cập vào tài nguyên dùng chung.</p>
     *
     * @param event Đối tượng chứa toàn bộ thông tin về lần đặt giá vừa xảy ra
     */
    void onBidPlaced(BidEvent event);

    /**
     * Được gọi khi trạng thái phiên đấu giá thay đổi.
     *
     * <p>Ví dụ các thay đổi trạng thái:</p>
     * <ul>
     *   <li>{@code OPEN → RUNNING}: Phiên bắt đầu nhận giá</li>
     *   <li>{@code RUNNING → FINISHED}: Hết giờ, xác định người thắng</li>
     *   <li>{@code FINISHED → PAID}: Thanh toán thành công</li>
     *   <li>{@code RUNNING → CANCELED}: Admin/Seller hủy phiên</li>
     * </ul>
     *
     * @param auction   Phiên đấu giá vừa đổi trạng thái
     * @param newStatus Trạng thái mới của phiên
     */
    void onAuctionStatusChanged(Auction auction, AuctionStatus newStatus);

    /**
     * Được gọi khi phiên đấu giá được gia hạn thêm thời gian (Anti-sniping).
     *
     * <p>Anti-sniping: nếu có bid trong {@code X} giây cuối → phiên tự động gia hạn thêm {@code Y} giây.
     * Observer cần cập nhật đồng hồ đếm ngược trên giao diện ngay lập tức.</p>
     *
     * @param auction      Phiên đấu giá vừa được gia hạn
     * @param extraSeconds Số giây được gia hạn thêm
     */
    void onAuctionExtended(Auction auction, int extraSeconds);
}
