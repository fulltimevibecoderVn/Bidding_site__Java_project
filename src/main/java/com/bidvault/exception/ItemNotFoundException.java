package com.bidvault.exception;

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
 */
public class ItemNotFoundException extends Exception {

    /**
     * Hằng số phiên bản serialization — bắt buộc khi kế thừa Exception (Serializable).
     * Ngăn {@code InvalidClassException} khi deserialize từ stream có phiên bản class cũ.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Tạo ngoại lệ với thông điệp mô tả sản phẩm không tìm thấy.
     *
     * @param message Mô tả chi tiết (ví dụ: "Item với ID 'xyz' không tồn tại trong hệ thống")
     */
    public ItemNotFoundException(String message) {
        super(message); // Chuyển message lên Exception để getMessage() trả về khi bắt
    }

    /**
     * Tạo ngoại lệ với thông điệp và nguyên nhân gốc.
     *
     * <p>Dùng khi muốn wrap một exception cấp thấp (ví dụ: {@link java.sql.SQLException})
     * thành ItemNotFoundException có nghĩa hơn cho tầng nghiệp vụ.</p>
     *
     * @param message Mô tả sản phẩm không tìm thấy
     * @param cause   Exception gốc gây ra lỗi — giữ để trace nguyên nhân gốc
     */
    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause); // Lưu cả message và cause vào Exception chain
    }
}
