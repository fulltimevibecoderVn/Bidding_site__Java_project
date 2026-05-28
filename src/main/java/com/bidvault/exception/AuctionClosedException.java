package com.bidvault.exception;

import com.bidvault.domain.auction.AuctionStatus;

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
 * @author Nhóm sinh viên
 * @version 1.0
 * @see AuctionStatus
 */
public class AuctionClosedException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public AuctionClosedException(String message) {
        super(message);
    }

    public AuctionClosedException(String message, Throwable cause) {
        super(message, cause);
    }
}
