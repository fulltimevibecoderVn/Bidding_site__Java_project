package com.bidvault.domain.auction;

/**
 * Enum AuctionStatus — định nghĩa toàn bộ các trạng thái của một phiên đấu giá.
 *
 * <pre>
 *   OPEN → RUNNING → FINISHED → PAID
 *                             → CANCELED
 * </pre>
 */
public enum AuctionStatus {

    /** Phiên mới tạo, chưa đến giờ bắt đầu, chưa nhận giá. */
    OPEN,

    /** Phiên đang diễn ra, đang nhận giá từ Bidder. */
    RUNNING,

    /** Phiên đã kết thúc, người thắng đã xác định, đang chờ thanh toán. */
    FINISHED,

    /** Đã thanh toán thành công — trạng thái kết thúc hoàn toàn. */
    PAID,

    /** Phiên bị hủy — không có giao dịch nào thành công. */
    CANCELED
}
