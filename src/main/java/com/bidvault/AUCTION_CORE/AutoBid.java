package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import java.io.Serializable;    // Import để AutoBid có thể truyền qua Socket
import java.time.LocalDateTime; // Import kiểu ngày giờ hiện đại của Java

/**
 * Lớp AutoBid - đại diện cho cấu hình đặt giá tự động của một Bidder trong một phiên.
 *
 * <p>Khi Bidder thiết lập Auto-Bid, hệ thống sẽ tự động đặt giá thay họ mỗi khi
 * có người khác vượt lên dẫn đầu, cho đến khi chạm giới hạn {@code maxBid}.</p>
 *
 * <p>Quy tắc Auto-Bid:</p>
 * <ol>
 *   <li>Khi Bidder B vượt qua Auto-Bid của Bidder A → hệ thống tự đặt giá = B's bid + increment</li>
 *   <li>Nếu giá tiếp theo > maxBid → AutoBid dừng lại, không đặt thêm</li>
 *   <li>Nếu hai AutoBid xung đột (cùng maxBid), ưu tiên AutoBid đăng ký trước ({@code createdAt})</li>
 * </ol>
 *
 * <p>Implements {@link Serializable} để có thể truyền qua Socket và lưu file.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see AuctionManager#processAutoBids(String, double)
 */
public class AutoBid implements Serializable { // Serializable để truyền qua mạng và lưu file

    /**
     * Hằng số phiên bản serialization.
     */
    private static final long serialVersionUID = 1L; // Phiên bản serialization, bắt buộc với Serializable

    /**
     * ID của Bidder đã đặt Auto-Bid này.
     * Dùng String ID để tránh circular reference khi serialize.
     */
    private final String bidderId; // ID chủ sở hữu AutoBid, bất biến

    /**
     * ID của phiên đấu giá mà AutoBid này nhắm đến.
     */
    private final String auctionId; // ID phiên đấu giá mục tiêu, bất biến

    /**
     * Giới hạn giá tối đa mà Bidder chấp nhận trả.
     * Hệ thống sẽ KHÔNG đặt giá vượt quá ngưỡng này.
     */
    private final double maxBid; // Giá tối đa, không bao giờ bị hệ thống vượt qua

    /**
     * Bước giá tối thiểu mỗi lần Auto-Bid tự động đặt.
     * Công thức: giá tự động tiếp theo = currentPrice + increment.
     */
    private final double increment; // Bước tăng giá tối thiểu mỗi lần auto-bid

    /**
     * Thời điểm AutoBid được đăng ký.
     * Dùng để phân giải xung đột: khi hai AutoBid có cùng maxBid,
     * AutoBid đăng ký trước (createdAt nhỏ hơn) được ưu tiên.
     */
    private final LocalDateTime createdAt; // Thời điểm tạo, dùng để phân giải xung đột ưu tiên

    /**
     * Cờ cho biết AutoBid này có đang hoạt động không.
     *
     * <p>Bị đặt thành {@code false} khi:</p>
     * <ul>
     *   <li>Bidder gọi {@code Bidder.removeAutoBid()}</li>
     *   <li>Giá thị trường đã vượt quá {@code maxBid}</li>
     *   <li>Phiên đấu giá kết thúc</li>
     * </ul>
     *
     * <p>{@code volatile} vì nhiều thread có thể kiểm tra và cập nhật cờ này.</p>
     */
    private volatile boolean isActive; // Trạng thái hoạt động; volatile để đọc/ghi an toàn từ nhiều thread

    /**
     * Constructor: tạo một cấu hình Auto-Bid mới, mặc định đang hoạt động.
     *
     * @param bidderId  ID Bidder sở hữu AutoBid này, không được null
     * @param auctionId ID phiên đấu giá mục tiêu, không được null
     * @param maxBid    Giá tối đa chấp nhận trả, phải lớn hơn giá khởi điểm
     * @param increment Bước tăng giá tối thiểu mỗi lần, phải > 0
     */
    public AutoBid(String bidderId, String auctionId, // Constructor: tạo AutoBid mới
                   double maxBid, double increment) {
        this.bidderId = bidderId;               // Gán ID chủ sở hữu
        this.auctionId = auctionId;             // Gán ID phiên đấu giá
        this.maxBid = maxBid;                   // Gán giá tối đa
        this.increment = increment;             // Gán bước tăng giá
        this.createdAt = LocalDateTime.now();   // Ghi lại thời điểm tạo để phân giải xung đột
        this.isActive = true;                   // Mặc định đang hoạt động ngay khi tạo
    }

    /**
     * Kiểm tra AutoBid này có nên đặt giá tại thời điểm hiện tại không.
     *
     * <p>Điều kiện để nên đặt giá:</p>
     * <ol>
     *   <li>AutoBid đang hoạt động ({@code isActive == true})</li>
     *   <li>Giá tiếp theo sẽ đặt (currentPrice + increment) không vượt quá maxBid</li>
     * </ol>
     *
     * @param currentPrice Giá cao nhất hiện tại của phiên đấu giá
     * @return {@code true} nếu AutoBid có thể và nên đặt giá mới
     */
    public boolean shouldBid(double currentPrice) { // Quyết định có nên bid hay không tại mức giá hiện tại
        if (!isActive) { // Kiểm tra AutoBid còn đang hoạt động không
            return false; // Nếu đã bị vô hiệu hóa thì không đặt giá
        }
        return calculateNextBid(currentPrice) <= maxBid; // Chỉ đặt nếu giá tiếp theo không vượt giới hạn tối đa
    }

    /**
     * Tính số tiền sẽ đặt ở lần Auto-Bid tiếp theo.
     *
     * <p>Công thức: {@code nextBid = currentPrice + increment}</p>
     *
     * <p>Lưu ý: caller phải kiểm tra {@code shouldBid()} trước,
     * vì {@code calculateNextBid()} không tự kiểm tra giới hạn maxBid.</p>
     *
     * @param currentPrice Giá cao nhất hiện tại của phiên
     * @return Số tiền sẽ đặt ở lần bid tự động tiếp theo
     */
    public double calculateNextBid(double currentPrice) { // Tính giá tự động tiếp theo
        return currentPrice + increment; // Giá tiếp theo = giá hiện tại + bước tăng tối thiểu
    }

    /**
     * Vô hiệu hóa AutoBid này, ngăn không cho hệ thống đặt giá thêm.
     *
     * <p>Thao tác này không thể hoàn tác. Sau khi gọi {@code deactivate()},
     * {@code shouldBid()} sẽ luôn trả về {@code false}.</p>
     */
    public void deactivate() { // Vô hiệu hóa AutoBid, ngăn đặt giá thêm
        this.isActive = false; // Tắt cờ hoạt động, AutoBid sẽ không còn phản ứng nữa
    }

    /**
     * Lấy ID Bidder chủ sở hữu AutoBid.
     *
     * @return Chuỗi ID Bidder
     */
    public String getBidderId() { // Getter: trả về ID chủ sở hữu
        return bidderId; // Trả về ID Bidder
    }

    /**
     * Lấy ID phiên đấu giá mục tiêu của AutoBid.
     *
     * @return Chuỗi ID phiên đấu giá
     */
    public String getAuctionId() { // Getter: trả về ID phiên đấu giá
        return auctionId; // Trả về ID phiên đấu giá
    }

    /**
     * Lấy giới hạn giá tối đa Bidder chấp nhận trả.
     *
     * @return Giá tối đa, luôn dương
     */
    public double getMaxBid() { // Getter: trả về giá tối đa
        return maxBid; // Trả về giới hạn giá tối đa
    }

    /**
     * Lấy bước tăng giá tối thiểu mỗi lần AutoBid đặt.
     *
     * @return Bước tăng giá, luôn dương
     */
    public double getIncrement() { // Getter: trả về bước tăng giá
        return increment; // Trả về bước tăng giá tối thiểu
    }

    /**
     * Lấy thời điểm AutoBid được đăng ký.
     *
     * @return {@link LocalDateTime} thời điểm tạo, không bao giờ null
     */
    public LocalDateTime getCreatedAt() { // Getter: trả về thời điểm tạo AutoBid
        return createdAt; // Trả về thời điểm tạo, dùng để phân giải xung đột
    }

    /**
     * Kiểm tra AutoBid có đang hoạt động không.
     *
     * @return {@code true} nếu đang hoạt động, {@code false} nếu đã bị vô hiệu hóa
     */
    public boolean isActive() { // Getter: kiểm tra trạng thái hoạt động
        return isActive; // Trả về trạng thái hoạt động của AutoBid
    }

    /**
     * Trả về chuỗi mô tả AutoBid, hữu ích khi debug.
     *
     * @return Chuỗi dạng {@code "AutoBid{bidderId='...', maxBid=..., increment=..., isActive=...}"}
     */
    @Override // Ghi đè toString() từ Object
    public String toString() { // Phương thức mô tả ngắn gọn AutoBid
        return "AutoBid{" +                          // Bắt đầu chuỗi mô tả
                "bidderId='" + bidderId + '\'' +      // Thêm ID chủ sở hữu
                ", auctionId='" + auctionId + '\'' +  // Thêm ID phiên đấu giá
                ", maxBid=" + maxBid +                // Thêm giá tối đa
                ", increment=" + increment +          // Thêm bước tăng giá
                ", isActive=" + isActive +            // Thêm trạng thái hoạt động
                '}';                                  // Kết thúc chuỗi
    }
}