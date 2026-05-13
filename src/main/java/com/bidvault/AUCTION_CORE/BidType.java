package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

/**
 * Enum BidType - phân loại nguồn gốc của một lần đặt giá.
 *
 * <p>Mỗi {@link BidTransaction} đều gắn với một {@code BidType} để hệ thống biết
 * lần đặt giá đó đến từ đâu:</p>
 * <ul>
 *   <li>Do người dùng tự nhấn nút → {@code MANUAL}</li>
 *   <li>Do hệ thống Auto-Bid tự động thực hiện → {@code AUTO}</li>
 *   <li>Do hệ thống nội bộ tạo ra (khởi tạo phiên, gia hạn...) → {@code SYSTEM}</li>
 * </ul>
 *
 * <p>Thông tin này hữu ích cho:</p>
 * <ul>
 *   <li>Hiển thị lịch sử đặt giá (phân biệt auto vs tay)</li>
 *   <li>Thống kê hành vi người dùng</li>
 *   <li>Debug khi xảy ra tranh chấp giá</li>
 * </ul>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidvault.AUCTION_CORE.BidTransaction
 * @see com.bidvault.AUCTION_CORE.AutoBid
 */
public enum BidType { // enum đảm bảo chỉ có 3 loại bid, không thể có giá trị ngoài danh sách này

    /**
     * Người dùng tự đặt giá thủ công qua giao diện JavaFX.
     * Đây là hành động trực tiếp từ Bidder.
     */
    MANUAL, // Đặt giá thủ công, do người dùng thao tác trực tiếp

    /**
     * Hệ thống Auto-Bid tự động đặt giá thay mặt Bidder.
     * Xảy ra khi có bid mới vượt giá hiện tại và AutoBid của Bidder còn hạn.
     */
    AUTO, // Đặt giá tự động, do AutoBid engine thực hiện

    /**
     * Lần đặt giá do hệ thống nội bộ tạo ra.
     * Ví dụ: ghi nhận giá khởi điểm, tạo bản ghi khi khởi tạo phiên.
     */
    SYSTEM // Đặt giá do hệ thống tạo ra (không phải người dùng thực)
}