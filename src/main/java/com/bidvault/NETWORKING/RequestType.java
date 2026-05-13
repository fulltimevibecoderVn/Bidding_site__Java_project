package com.bidvault.NETWORKING; // Khai báo package chứa các lớp liên quan đến giao tiếp mạng

/**
 * Enum RequestType - Phân loại các loại yêu cầu từ Client → Server.
 *
 * <p>Mỗi {@link Request} mang một {@code RequestType} để Server biết
 * cần chuyển đến controller nào xử lý.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public enum RequestType { // Khai báo enum loại yêu cầu từ Client lên Server

    /** Yêu cầu đăng nhập (username, password). */
    LOGIN, // Đăng nhập

    /** Yêu cầu đăng ký tài khoản mới. */
    REGISTER, // Đăng ký

    /** Yêu cầu đăng xuất. */
    LOGOUT, // Đăng xuất

    /** Yêu cầu tạo phiên đấu giá mới (Seller). */
    CREATE_AUCTION, // Tạo phiên đấu giá

    /** Yêu cầu đặt giá vào một phiên (Bidder). */
    PLACE_BID, // Đặt giá

    /** Yêu cầu lấy danh sách tất cả phiên đấu giá. */
    GET_AUCTIONS, // Lấy danh sách phiên

    /** Yêu cầu lấy chi tiết một phiên đấu giá. */
    GET_AUCTION_DETAILS, // Lấy chi tiết phiên

    /** Yêu cầu thiết lập auto-bid (Bidder). */
    SET_AUTO_BID, // Thiết lập đặt giá tự động

    /** Yêu cầu tạo sản phẩm mới (Seller). */
    CREATE_ITEM, // Tạo sản phẩm

    /** Yêu cầu cập nhật thông tin sản phẩm. */
    UPDATE_ITEM, // Cập nhật sản phẩm

    /** Yêu cầu xóa sản phẩm. */
    DELETE_ITEM, // Xóa sản phẩm

    /** Yêu cầu lấy danh sách sản phẩm. */
    GET_ITEMS, // Lấy danh sách sản phẩm

    /** Yêu cầu lấy thông tin profile người dùng. */
    GET_PROFILE, // Lấy thông tin cá nhân

    /** Yêu cầu cập nhật thông tin profile. */
    UPDATE_PROFILE // Cập nhật thông tin cá nhân
}