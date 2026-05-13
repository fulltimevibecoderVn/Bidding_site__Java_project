package com.bidvault.EXCEPTIONS; // Khai báo package chứa các lớp ngoại lệ tự định nghĩa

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
public class AuthenticationException extends Exception { // Kế thừa Exception (checked exception)

    /**
     * Hằng số phiên bản serialization.
     * Bắt buộc vì Exception implement Serializable.
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialize

    /**
     * Tạo AuthenticationException với thông điệp lỗi cụ thể.
     *
     * <p><b>Ví dụ sử dụng:</b></p>
     * <pre>
     *   throw new AuthenticationException("Tài khoản đã bị khóa!");
     * </pre>
     *
     * @param message Thông điệp mô tả nguyên nhân lỗi xác thực.
     */
    public AuthenticationException(String message) { // Constructor nhận thông điệp lỗi
        super(message); // Chuyển thông điệp lên lớp cha Exception để lưu trữ
    }

    /**
     * Tạo AuthenticationException với thông điệp và nguyên nhân gốc.
     *
     * <p>Dùng khi exception này được sinh ra từ một exception khác (exception chaining).</p>
     *
     * @param message Thông điệp mô tả lỗi.
     * @param cause   Exception gốc gây ra lỗi này.
     */
    public AuthenticationException(String message, Throwable cause) { // Constructor với cause
        super(message, cause); // Chuyển cả thông điệp và nguyên nhân lên Exception
    }
}