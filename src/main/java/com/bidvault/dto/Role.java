package com.bidvault.dto;

/**
 * Enum Role — vai trò người dùng trong tầng UI/dto của hệ thống.
 *
 * <p>Song song với {@link com.bidvault.domain.user.UserRole} ở tầng domain,
 * {@code Role} được dùng trong các DTO và controller để tránh phụ thuộc trực tiếp
 * vào lớp domain khi truyền dữ liệu giữa các tầng.</p>
 */
public enum Role {

    /** Người đặt giá — có thể xem và tham gia đấu giá. */
    BIDDER,

    /** Người bán — có thể đăng sản phẩm lên hệ thống để đấu giá. */
    SELLER,

    /** Quản trị viên — có toàn quyền quản lý người dùng, sản phẩm và phiên đấu giá. */
    ADMIN
}
