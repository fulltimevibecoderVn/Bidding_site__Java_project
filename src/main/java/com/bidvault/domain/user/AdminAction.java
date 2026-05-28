package com.bidvault.domain.user;

/**
 * Enum AdminAction - Liệt kê các hành động quản trị mà Admin có thể thực hiện.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
enum AdminAction {

    /** Kích hoạt tài khoản người dùng hoặc phiên đấu giá. */
    ACTIVATE,

    /** Khóa / vô hiệu hóa tài khoản người dùng hoặc phiên đấu giá. */
    DEACTIVATE,

    /** Xóa vĩnh viễn khỏi hệ thống. */
    DELETE,

    /** Xem thông tin chi tiết mà không thay đổi dữ liệu. */
    VIEW
}
