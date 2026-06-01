package com.bidvault.exception;

import java.io.Serial;

/**
 * Ngoại lệ InvalidBidException - ném ra khi một lần đặt giá vi phạm quy tắc nghiệp vụ.
 *
 * <p>Các tình huống ném ngoại lệ này:</p>
 * <ul>
 *   <li>Giá đặt &le; giá hiện tại của phiên đấu giá</li>
 *   <li>ID Bidder null hoặc rỗng</li>
 *   <li>Người đang dẫn đầu tự đặt lại (không có đối thủ)</li>
 *   <li>Giá đặt âm hoặc bằng 0</li>
 * </ul>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class InvalidBidException extends Exception {

    /**
     * Hằng số phiên bản serialization — bắt buộc khi kế thừa Exception (Serializable).
     * Đảm bảo tương thích khi deserialize object từ stream cũ.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Tạo ngoại lệ với thông điệp mô tả lý do bid không hợp lệ.
     *
     * @param message Mô tả chi tiết lý do (ví dụ: "Giá đặt phải lớn hơn giá hiện tại")
     */
    public InvalidBidException(String message) {
        super(message); // Chuyển thông điệp lên Exception để getMessage() trả về khi bắt
    }

    /**
     * Tạo ngoại lệ với thông điệp và nguyên nhân gốc.
     *
     * <p>Dùng để wrap exception cấp thấp (ví dụ: {@link ArithmeticException})
     * thành InvalidBidException mà vẫn giữ stack trace gốc.</p>
     *
     * @param message Mô tả lý do bid không hợp lệ
     * @param cause   Exception gốc gây ra lỗi — lưu để dễ debug
     */
    public InvalidBidException(String message, Throwable cause) {
        super(message, cause); // Lưu cả message và cause vào Exception chain
    }
}
