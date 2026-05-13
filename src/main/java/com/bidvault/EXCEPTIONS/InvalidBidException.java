package com.bidvault.EXCEPTIONS; // Khai báo package con chứa các ngoại lệ của auction core

import java.io.Serial;

/**
 * Ngoại lệ InvalidBidException - ném ra khi một lần đặt giá vi phạm quy tắc nghiệp vụ.
 *
 * <p>Các tình huống ném ngoại lệ này:</p>
 * <ul>
 *   <li>Giá đặt <= giá hiện tại của phiên đấu giá</li>
 *   <li>ID Bidder null hoặc rỗng</li>
 *   <li>Người đang dẫn đầu tự đặt lại (không có đối thủ)</li>
 *   <li>Giá đặt âm hoặc bằng 0</li>
 * </ul>
 *
 * <p>Kế thừa {@link Exception} (checked exception) để buộc caller phải xử lý
 * hoặc khai báo {@code throws}, tránh bỏ sót lỗi nghiệp vụ quan trọng.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidvault.AUCTION_CORE.Auction#placeBid(String, double)
 */
public class InvalidBidException extends Exception { // Checked exception: caller buộc phải xử lý

    /**
     * Hằng số phiên bản serialization.
     * Bắt buộc khi kế thừa {@link Exception} (vốn implement {@link java.io.Serializable}).
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization cho Exception

    /**
     * Tạo InvalidBidException với thông điệp mô tả lý do vi phạm.
     *
     * @param message Mô tả chi tiết tại sao giá đặt không hợp lệ
     */
    public InvalidBidException(String message) { // Constructor: truyền thông điệp lỗi lên Exception
        super(message); // Gọi constructor của Exception để lưu thông điệp lỗi
    }

    /**
     * Tạo InvalidBidException với thông điệp và nguyên nhân gốc.
     *
     * @param message Mô tả chi tiết lý do vi phạm
     * @param cause   Ngoại lệ nguyên nhân gốc gây ra lỗi này (có thể null)
     */
    public InvalidBidException(String message, Throwable cause) { // Constructor mở rộng: thêm cause
        super(message, cause); // Gọi constructor của Exception với cả message và cause
    }
}