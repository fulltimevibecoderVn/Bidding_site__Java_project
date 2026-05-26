package com.bidvault.EXCEPTIONS;

import java.io.Serial;

/**
 * Ngoại lệ ItemNotFoundException — ném ra khi không tìm thấy sản phẩm theo ID.
 *
 * <p>Các tình huống ném ngoại lệ này:</p>
 * <ul>
 *   <li>Tìm kiếm sản phẩm với ID không tồn tại trong database</li>
 *   <li>Tham chiếu đến sản phẩm đã bị xóa</li>
 *   <li>Truy cập sản phẩm không thuộc quyền của người dùng hiện tại</li>
 * </ul>
 *
 * <p>Kế thừa {@link Exception} (checked exception) để buộc caller phải xử lý
 * hoặc khai báo {@code throws}.</p>
 */
public class ItemNotFoundException extends Exception {

    /** Hằng số phiên bản serialization — bắt buộc khi kế thừa {@link Exception}. */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Tạo ItemNotFoundException với thông điệp mô tả chi tiết.
     *
     * @param message Thông điệp mô tả sản phẩm không tìm thấy (bao gồm ID nếu có)
     */
    public ItemNotFoundException(String message) {
        super(message);
    }

    /**
     * Tạo ItemNotFoundException với thông điệp và nguyên nhân gốc.
     *
     * @param message Thông điệp mô tả lỗi
     * @param cause   Ngoại lệ nguyên nhân gốc (ví dụ: SQLException)
     */
    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
