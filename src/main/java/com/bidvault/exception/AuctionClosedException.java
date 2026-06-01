package com.bidvault.exception;

import java.io.Serial;

import com.bidvault.domain.auction.AuctionStatus;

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
