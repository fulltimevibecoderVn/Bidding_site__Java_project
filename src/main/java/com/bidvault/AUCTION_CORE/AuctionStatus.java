package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

/**
 * Enum AuctionStatus - định nghĩa toàn bộ các trạng thái có thể có của một phiên đấu giá.
 *
 * <p>Một phiên đấu giá đi qua các trạng thái theo thứ tự xác định:</p>
 * <pre>
 *   OPEN → RUNNING → FINISHED → PAID
 *                             → CANCELED
 * </pre>
 *
 * <p>Việc dùng enum thay vì String/int để biểu diễn trạng thái giúp:</p>
 * <ul>
 *   <li>Tránh lỗi typo (viết sai tên trạng thái)</li>
 *   <li>Compiler kiểm tra tại thời điểm biên dịch</li>
 *   <li>Dễ dùng trong switch-case và so sánh</li>
 * </ul>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 */
public enum AuctionStatus { // enum không thể kế thừa hay bị kế thừa, đảm bảo tập giá trị cố định

    /**
     * Phiên đấu giá đã được tạo nhưng chưa bắt đầu nhận giá.
     * Đây là trạng thái ban đầu ngay sau khi Seller tạo phiên.
     */
    OPEN, // Phiên mới tạo, chưa có ai đặt giá, chưa đến giờ bắt đầu

    /**
     * Phiên đấu giá đang diễn ra, đang nhận giá từ Bidder.
     * Chuyển từ {@code OPEN} sang khi phiên được kích hoạt (gọi {@code start()}).
     */
    RUNNING, // Phiên đang hoạt động, đang nhận giá đặt

    /**
     * Phiên đấu giá đã kết thúc (hết thời gian hoặc bị đóng thủ công).
     * Người thắng đã được xác định (nếu có bid), đang chờ thanh toán.
     */
    FINISHED, // Phiên đã kết thúc, chờ xử lý thanh toán

    /**
     * Phiên đấu giá đã hoàn tất toàn bộ: người thắng đã thanh toán thành công.
     * Đây là trạng thái kết thúc thành công cuối cùng.
     */
    PAID, // Đã thanh toán, phiên khép lại hoàn toàn

    /**
     * Phiên đấu giá bị hủy (do Admin hoặc Seller, hoặc không có ai đặt giá).
     * Đây là trạng thái kết thúc không thành công.
     */
    CANCELED // Phiên bị hủy, không có giao dịch nào thành công
}