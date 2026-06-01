package com.bidvault.exception;

import java.io.Serial;

/**
 * Ngoại lệ AuthenticationException - ném ra khi xác thực người dùng thất bại.
 *
 * <p>Kế thừa từ {@link Exception} (checked exception), buộc nơi gọi phải
 * xử lý bằng try-catch hoặc khai báo throws.</p>
 *
 * <b>Các tình huống ném exception này:</b>
 * <ul>
 *   <li>Đăng nhập với sai username/password</li>
 *   <li>Thực hiện thao tác khi chưa đăng nhập</li>
 *   <li>Token phiên làm việc hết hạn</li>
 * </ul>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class AuthenticationException extends Exception {

    /**
     * Hằng số phiên bản serialization — bắt buộc khi implement Serializable qua Exception.
     * Ngăn {@code InvalidClassException} khi deserialize object từ phiên bản cũ.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Tạo ngoại lệ với thông điệp mô tả nguyên nhân thất bại.
     *
     * @param message Mô tả nguyên nhân (ví dụ: "Sai username hoặc password")
     */
    public AuthenticationException(String message) {
        super(message); // Truyền thông điệp lên Exception để getMessage() trả về sau
    }

    /**
     * Tạo ngoại lệ với thông điệp và nguyên nhân gốc (cause).
     *
     * <p>Dùng khi muốn wrap một exception khác (ví dụ: SQLException)
     * để giữ stack trace gốc mà vẫn ném exception của domain.</p>
     *
     * @param message Mô tả nguyên nhân
     * @param cause   Exception gốc gây ra lỗi — lưu trong chain để debug
     */
    public AuthenticationException(String message, Throwable cause) {
        super(message, cause); // Lưu cả message lẫn cause vào Exception chain
    }
}
