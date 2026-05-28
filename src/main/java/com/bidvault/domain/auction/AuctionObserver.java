package com.bidvault.domain.auction;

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
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see BidEvent
 */
public interface AuctionObserver {

    /**
     * Được gọi khi có một lần đặt giá hợp lệ mới trong phiên đấu giá.
     *
     * @param event Đối tượng chứa toàn bộ thông tin về lần đặt giá vừa xảy ra
     */
    void onBidPlaced(BidEvent event);

    /**
     * Được gọi khi trạng thái phiên đấu giá thay đổi.
     *
     * @param auction   Phiên đấu giá vừa đổi trạng thái
     * @param newStatus Trạng thái mới của phiên
     */
    void onAuctionStatusChanged(Auction auction, AuctionStatus newStatus);

    /**
     * Được gọi khi phiên đấu giá được gia hạn thêm thời gian (Anti-sniping).
     *
     * @param auction      Phiên đấu giá vừa được gia hạn
     * @param extraSeconds Số giây được gia hạn thêm
     */
    void onAuctionExtended(Auction auction, int extraSeconds);
}
