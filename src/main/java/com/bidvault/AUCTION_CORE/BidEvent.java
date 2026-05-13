package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import java.io.Serial;
import java.io.Serializable;    // Import để BidEvent có thể truyền qua Socket (Client-Server)
import java.time.LocalDateTime; // Import kiểu ngày giờ hiện đại của Java

/**
 * Lớp BidEvent - đóng gói toàn bộ thông tin về một sự kiện đặt giá.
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
public class BidEvent implements Serializable { // Serializable: có thể gửi qua mạng hoặc lưu file

    /**
     * Hằng số phiên bản serialization.
     * Bắt buộc khi implement Serializable để tránh lỗi InvalidClassException.
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization

    /**
     * ID của phiên đấu giá nơi sự kiện xảy ra.
     * Dùng String ID thay vì tham chiếu {@code Auction} để tránh circular reference
     * khi serialize (Auction chứa danh sách BidEvent, BidEvent chứa lại Auction → vòng lặp).
     */
    private final String auctionId; // ID phiên đấu giá, không thay đổi sau khi tạo

    /**
     * Giao dịch đặt giá cụ thể vừa được chấp nhận.
     * Chứa đầy đủ: ai đặt, bao nhiêu tiền, lúc mấy giờ, loại bid gì.
     */
    private final BidTransaction transaction; // Giao dịch đặt giá kèm theo sự kiện này

    /**
     * Giá cao nhất TRƯỚC khi bid này được chấp nhận.
     * Hữu ích để tính toán mức tăng giá và hiển thị lên biểu đồ (Bid History Visualization).
     */
    private final double previousPrice; // Giá ngay trước khi có bid này

    /**
     * Giá cao nhất MỚI sau khi bid này được chấp nhận.
     * Luôn lớn hơn {@code previousPrice} (đã được kiểm tra trong {@code Auction.placeBid()}).
     */
    private final double newPrice; // Giá mới sau khi chấp nhận bid

    /**
     * Thời điểm sự kiện xảy ra (tức thời gian bid được chấp nhận).
     * Được gán tại thời điểm tạo BidEvent để đảm bảo tính chính xác.
     */
    private final LocalDateTime timestamp; // Thời điểm sự kiện diễn ra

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
    public BidEvent(String auctionId, BidTransaction transaction, // Constructor: gán đầy đủ thông tin sự kiện
                    double previousPrice, double newPrice) {
        this.auctionId = auctionId;         // Gán ID phiên đấu giá
        this.transaction = transaction;     // Gán giao dịch đặt giá
        this.previousPrice = previousPrice; // Gán giá trước đó
        this.newPrice = newPrice;           // Gán giá mới
        this.timestamp = LocalDateTime.now(); // Ghi lại thời điểm sự kiện được tạo
    }

    /**
     * Lấy ID của phiên đấu giá nơi sự kiện xảy ra.
     *
     * @return Chuỗi ID phiên đấu giá, không bao giờ null
     */
    public String getAuctionId() { // Getter: trả về ID phiên đấu giá
        return auctionId; // Trả về ID phiên đấu giá
    }

    /**
     * Lấy giao dịch đặt giá kèm theo sự kiện.
     *
     * @return Đối tượng {@link BidTransaction} chứa chi tiết giao dịch
     */
    public BidTransaction getTransaction() { // Getter: trả về giao dịch đặt giá
        return transaction; // Trả về giao dịch đặt giá
    }

    /**
     * Lấy giá cao nhất trước khi bid này xảy ra.
     *
     * @return Giá trước đó, >= 0
     */
    public double getPreviousPrice() { // Getter: trả về giá trước khi có bid này
        return previousPrice; // Trả về giá trước khi bid
    }

    /**
     * Lấy giá cao nhất mới sau khi bid này được chấp nhận.
     *
     * @return Giá mới, luôn lớn hơn {@code previousPrice}
     */
    public double getNewPrice() { // Getter: trả về giá mới sau khi bid
        return newPrice; // Trả về giá mới sau khi bid
    }

    /**
     * Lấy thời điểm sự kiện xảy ra.
     *
     * @return {@link LocalDateTime} thời điểm tạo BidEvent
     */
    public LocalDateTime getTimestamp() { // Getter: trả về thời điểm sự kiện
        return timestamp; // Trả về thời gian xảy ra sự kiện
    }

    /**
     * Tính mức tăng giá của bid này so với giá trước.
     *
     * <p>Hữu ích khi hiển thị thông báo: "Giá vừa tăng thêm X VNĐ".</p>
     *
     * @return Hiệu số {@code newPrice - previousPrice}, luôn dương
     */
    public double getPriceIncrease() { // Phương thức tiện ích: tính mức tăng giá
        return newPrice - previousPrice; // Hiệu giữa giá mới và giá cũ
    }

    /**
     * Trả về chuỗi mô tả sự kiện, hữu ích khi debug hoặc ghi log.
     *
     * @return Chuỗi dạng {@code "BidEvent{auctionId='...', newPrice=..., previousPrice=...}"}
     */
    @Override // Ghi đè toString() từ Object
    public String toString() { // Phương thức trả về mô tả ngắn gọn của sự kiện
        return "BidEvent{" +                            // Bắt đầu chuỗi mô tả
                "auctionId='" + auctionId + '\'' +      // Thêm ID phiên đấu giá
                ", newPrice=" + newPrice +              // Thêm giá mới
                ", previousPrice=" + previousPrice +    // Thêm giá cũ
                ", timestamp=" + timestamp +            // Thêm thời điểm
                '}';                                    // Kết thúc chuỗi
    }
}