package com.bidvault.EXCEPTIONS; // Khai báo package con chứa các ngoại lệ của auction core

import java.io.Serial;

/**
 * Ngoại lệ ItemNotFoundException - ném ra khi tìm kiếm sản phẩm không tồn tại trong hệ thống.
 *
 * <p>Các tình huống ném ngoại lệ này:</p>
 * <ul>
 *   <li>Tìm sản phẩm theo ID nhưng ID không tồn tại</li>
 *   <li>Tạo phiên đấu giá với itemId không có trong kho</li>
 *   <li>Seller xóa sản phẩm nhưng ID không khớp</li>
 * </ul>
 *
 * <p>Kế thừa {@link Exception} (checked exception) để buộc caller xử lý
 * tình huống sản phẩm không tìm thấy thay vì để NPE âm thầm.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class ItemNotFoundException extends Exception { // Checked exception: buộc xử lý khi item không tìm thấy

    /**
     * Hằng số phiên bản serialization.
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization cho Exception

    /**
     * Tạo ItemNotFoundException với thông điệp mô tả sản phẩm không tìm thấy.
     *
     * @param message Mô tả chi tiết, nên bao gồm ID đang tìm, ví dụ: "Không tìm thấy Item với id=abc-123"
     */
    public ItemNotFoundException(String message) { // Constructor: truyền thông điệp lỗi
        super(message); // Gọi constructor của Exception để lưu thông điệp
    }

    /**
     * Tạo ItemNotFoundException với thông điệp và nguyên nhân gốc.
     *
     * @param message Mô tả chi tiết sản phẩm không tìm thấy
     * @param cause   Ngoại lệ nguyên nhân gốc (có thể null)
     */
    public ItemNotFoundException(String message, Throwable cause) { // Constructor mở rộng: thêm cause
        super(message, cause); // Gọi constructor của Exception với cả message và cause
    }
}