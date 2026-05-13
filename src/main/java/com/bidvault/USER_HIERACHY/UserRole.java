package com.bidvault.USER_HIERACHY; // Khai báo package chứa các lớp thực thể

/**
 * Enum UserRole - Liệt kê các vai trò người dùng trong hệ thống đấu giá.
 *
 * <p>Dùng enum thay vì String để:</p>
 * <ul>
 *   <li>Tránh lỗi typo (viết sai tên vai trò)</li>
 *   <li>Hỗ trợ switch-case an toàn</li>
 *   <li>Tự động kiểm tra kiểu tại compile-time</li>
 * </ul>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public enum UserRole { // Khai báo enum (kiểu liệt kê) tên UserRole

    /**
     * Người đặt giá - có thể tham gia đấu giá, xem sản phẩm, xem lịch sử đặt giá.
     */
    BIDDER, // Vai trò người mua / người đặt giá

    /**
     * Người bán - có thể đăng sản phẩm lên hệ thống để đấu giá.
     */
    SELLER, // Vai trò người bán

    /**
     * Quản trị viên - có toàn quyền quản lý người dùng, sản phẩm và phiên đấu giá.
     */
    ADMIN // Vai trò quản trị viên hệ thống
}