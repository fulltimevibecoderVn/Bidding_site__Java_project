package com.bidvault.exception;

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
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class InvalidBidException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidBidException(String message) {
        super(message);
    }

    public InvalidBidException(String message, Throwable cause) {
        super(message, cause);
    }
}
