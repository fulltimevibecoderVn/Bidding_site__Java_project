package com.bidvault.domain.auction;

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
 * @author Nhóm sinh viên
 * @version 1.0
 * @see BidTransaction
 * @see AutoBid
 */
public enum BidType {

    /**
     * Người dùng tự đặt giá thủ công qua giao diện JavaFX.
     * Đây là hành động trực tiếp từ Bidder.
     */
    MANUAL,

    /**
     * Hệ thống Auto-Bid tự động đặt giá thay mặt Bidder.
     * Xảy ra khi có bid mới vượt giá hiện tại và AutoBid của Bidder còn hạn.
     */
    AUTO,

    /**
     * Lần đặt giá do hệ thống nội bộ tạo ra.
     * Ví dụ: ghi nhận giá khởi điểm, tạo bản ghi khi khởi tạo phiên.
     */
    SYSTEM
}
