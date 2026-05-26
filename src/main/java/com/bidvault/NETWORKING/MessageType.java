package com.bidvault.NETWORKING; // Khai báo package chứa các lớp liên quan đến giao tiếp mạng

/**
 * Enum MessageType - Phân loại các loại thông điệp Server → Client (push realtime).
 *
 * <p>Khác với {@link RequestType} (Client → Server theo yêu cầu), {@code MessageType}
 * là các thông điệp Server chủ động đẩy xuống Client khi có sự kiện xảy ra.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public enum MessageType { // Khai báo enum loại thông điệp từ Server đến Client

    /** Server thông báo có bid mới trong phiên đấu giá ({@link com.bidvault.AUCTION_CORE.BidEvent}). */
    BID_UPDATE, // Có bid mới: cập nhật giá và người dẫn đầu

    /** Server thông báo trạng thái phiên đấu giá thay đổi (OPEN→RUNNING→FINISHED...). */
    AUCTION_STATUS_CHANGE, // Trạng thái phiên thay đổi

    /** Server gửi thông báo cá nhân đến một User cụ thể (ví dụ: thắng đấu giá). */
    USER_NOTIFICATION, // Thông báo cho một người dùng cụ thể

    /** Server gửi thông báo hệ thống (bảo trì, lỗi kết nối, shutdown...). */
    SYSTEM_MESSAGE, // Thông báo hệ thống

    /** Người dùng đã cập nhật thông tin cá nhân (senderId = username, payload = fullName). */
    PROFILE_UPDATED // Dùng để Admin biết ai đã thay đổi profile
}