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

    @Serial
    private static final long serialVersionUID = 1L;

    public ItemNotFoundException(String message) {
        super(message);
    }

    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
