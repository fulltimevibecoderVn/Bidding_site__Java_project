package com.bidvault.AUCTION_CORE;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Lớp BidEvent — đóng gói toàn bộ thông tin về một sự kiện đặt giá.
 *
 * <p>Đây là đối tượng được truyền cho tất cả {@link AuctionObserver} khi có một
 * lần đặt giá mới xảy ra. Thay vì truyền nhiều tham số rời rạc, hệ thống đóng gói
 * hết vào một {@code BidEvent} duy nhất.</p>
 *
 * <p>Lớp này implements {@link Serializable} để có thể:</p>
 * <ul>
 *   <li>Gửi qua Socket từ Server → Client</li>
 *   <li>Lưu vào file log nếu cần</li>
 * </ul>
 *
 * <p>Lớp được thiết kế <b>bất biến (immutable)</b>: tất cả fields được gán một lần
 * trong constructor và không có setter. Điều này đảm bảo an toàn trong môi trường
 * đa luồng (thread-safe khi đọc).</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see AuctionObserver
 * @see BidTransaction
 * @see Auction
 */
public class BidEvent implements Serializable {

    /** Hằng số phiên bản serialization — tránh {@code InvalidClassException} khi deserialize. */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * ID của phiên đấu giá nơi sự kiện xảy ra.
     * Dùng String ID thay vì tham chiếu {@code Auction} để tránh circular reference
     * khi serialize (Auction chứa danh sách BidEvent, BidEvent chứa lại Auction → vòng lặp).
     */
    private final String auctionId;

    /**
     * Giao dịch đặt giá cụ thể vừa được chấp nhận.
     * Chứa đầy đủ: ai đặt, bao nhiêu tiền, lúc mấy giờ, loại bid gì.
     */
    private final BidTransaction transaction;

    /**
     * Giá cao nhất TRƯỚC khi bid này được chấp nhận.
     * Hữu ích để tính toán mức tăng giá và hiển thị lên biểu đồ (Bid History Visualization).
     */
    private final double previousPrice;

    /**
     * Giá cao nhất MỚI sau khi bid này được chấp nhận.
     * Luôn lớn hơn {@code previousPrice} (đã được kiểm tra trong {@code Auction.placeBid()}).
     */
    private final double newPrice;

    /**
     * Thời điểm sự kiện xảy ra (tức thời gian bid được chấp nhận).
     * Được gán tại thời điểm tạo BidEvent để đảm bảo tính chính xác.
     */
    private final LocalDateTime timestamp;

    /**
     * Constructor duy nhất: tạo một BidEvent với đầy đủ thông tin.
     *
     * <p>Sau khi tạo, đối tượng là bất biến hoàn toàn.</p>
     *
     * @param auctionId     ID của phiên đấu giá nơi bid xảy ra, không được null
     * @param transaction   Giao dịch đặt giá vừa được chấp nhận, không được null
     * @param previousPrice Giá trước khi có bid này (>= 0)
     * @param newPrice      Giá sau khi có bid này (> previousPrice)
     */
    public BidEvent(String auctionId, BidTransaction transaction,
                    double previousPrice, double newPrice) {
        this.auctionId     = auctionId;
        this.transaction   = transaction;
        this.previousPrice = previousPrice;
        this.newPrice      = newPrice;
        this.timestamp     = LocalDateTime.now();
    }

    /** @return ID của phiên đấu giá, không bao giờ null. */
    public String getAuctionId() { return auctionId; }

    /** @return Đối tượng {@link BidTransaction} chứa chi tiết giao dịch. */
    public BidTransaction getTransaction() { return transaction; }

    /** @return Giá cao nhất trước khi bid này xảy ra, >= 0. */
    public double getPreviousPrice() { return previousPrice; }

    /** @return Giá cao nhất mới sau khi bid được chấp nhận, luôn > {@code previousPrice}. */
    public double getNewPrice() { return newPrice; }

    /** @return {@link LocalDateTime} thời điểm tạo BidEvent. */
    public LocalDateTime getTimestamp() { return timestamp; }

    /**
     * Tính mức tăng giá của bid này so với giá trước.
     *
     * <p>Hữu ích khi hiển thị thông báo: "Giá vừa tăng thêm X VNĐ".</p>
     *
     * @return Hiệu số {@code newPrice - previousPrice}, luôn dương.
     */
    public double getPriceIncrease() { return newPrice - previousPrice; }

    /** @return Chuỗi dạng {@code "BidEvent{auctionId='...', newPrice=..., previousPrice=...}"}. */
    @Override
    public String toString() {
        return "BidEvent{auctionId='" + auctionId + '\''
                + ", newPrice=" + newPrice
                + ", previousPrice=" + previousPrice
                + ", timestamp=" + timestamp + '}';
    }
}
