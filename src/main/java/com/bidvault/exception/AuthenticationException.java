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

    @Serial
    private static final long serialVersionUID = 1L;

    public AuthenticationException(String message) {
        super(message);
    }

    public AuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
