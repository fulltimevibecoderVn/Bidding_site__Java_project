package com.bidvault.ITEM_HIERACHY; // Khai báo package chứa các lớp liên quan đến sản phẩm

/**
 * Enum ItemCategory - Liệt kê các danh mục sản phẩm trong hệ thống đấu giá.
 *
 * <p>Được dùng trong {@link Item} để phân loại sản phẩm,
 * và trong {@code ItemFactory} để quyết định tạo loại Item nào.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public enum ItemCategory { // Khai báo enum danh mục sản phẩm

    /** Thiết bị điện tử: điện thoại, laptop, máy tính bảng, v.v. */
    ELECTRONICS, // Danh mục điện tử

    /** Tác phẩm nghệ thuật: tranh, tượng, ảnh, v.v. */
    ART, // Danh mục nghệ thuật

    /** Phương tiện di chuyển: ô tô, xe máy, thuyền, v.v. */
    VEHICLE, // Danh mục xe cộ

    /** Danh mục khác không thuộc 3 loại trên. */
    OTHER // Danh mục khác
}