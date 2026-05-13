package com.bidvault.USER_HIERACHY; // Khai báo package chứa các lớp thực thể

/**
 * Enum AdminAction - Liệt kê các hành động quản trị mà Admin có thể thực hiện.
 *
 * <p>Dùng trong phương thức {@link Admin#manageUser} và {@link Admin#manageAuction}
 * để xác định loại tác vụ cần thực hiện.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
enum AdminAction { // Enum nội bộ (package-private) cho hành động của Admin

    /** Kích hoạt tài khoản người dùng hoặc phiên đấu giá. */
    ACTIVATE, // Kích hoạt

    /** Khóa / vô hiệu hóa tài khoản người dùng hoặc phiên đấu giá. */
    DEACTIVATE, // Vô hiệu hóa / khóa

    /** Xóa vĩnh viễn khỏi hệ thống (cần cẩn thận!). */
    DELETE, // Xóa

    /** Xem thông tin chi tiết mà không thay đổi dữ liệu. */
    VIEW // Xem thông tin
}