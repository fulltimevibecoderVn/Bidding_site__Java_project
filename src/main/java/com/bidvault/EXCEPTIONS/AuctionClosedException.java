package com.bidvault.EXCEPTIONS; // Khai báo package con chứa các ngoại lệ của auction core

import com.bidvault.AUCTION_CORE.AuctionStatus; // Import enum trạng thái phiên đấu giá

import java.io.Serial;

/**
 * Ngoại lệ AuctionClosedException - ném ra khi cố đặt giá vào phiên không ở trạng thái RUNNING.
 *
 * <p>Các tình huống ném ngoại lệ này:</p>
 * <ul>
 *   <li>Phiên còn đang OPEN (chưa bắt đầu nhận giá)</li>
 *   <li>Phiên đã FINISHED (đã kết thúc)</li>
 *   <li>Phiên đã PAID (đã thanh toán)</li>
 *   <li>Phiên đã CANCELED (đã bị hủy)</li>
 * </ul>
 *
 * <p>Kế thừa {@link Exception} (checked exception) để buộc caller phải xử lý,
 * tránh để người dùng đặt giá vào phiên không hợp lệ mà không biết.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidvault.AUCTION_CORE.Auction#placeBid(String, double)
 * @see AuctionStatus
 */
public class AuctionClosedException extends Exception { // Checked exception: buộc xử lý tình huống phiên đóng

    /**
     * Hằng số phiên bản serialization.
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization cho Exception

    /**
     * Tạo AuctionClosedException với thông điệp mô tả trạng thái vi phạm.
     *
     * @param message Mô tả chi tiết tại sao không thể đặt giá (bao gồm trạng thái hiện tại)
     */
    public AuctionClosedException(String message) { // Constructor: truyền thông điệp lỗi
        super(message); // Gọi constructor của Exception để lưu thông điệp
    }

    /**
     * Tạo AuctionClosedException với thông điệp và nguyên nhân gốc.
     *
     * @param message Mô tả chi tiết lý do không thể đặt giá
     * @param cause   Ngoại lệ nguyên nhân gốc (có thể null)
     */
    public AuctionClosedException(String message, Throwable cause) { // Constructor mở rộng: thêm cause
        super(message, cause); // Gọi constructor của Exception với cả message và cause
    }
}