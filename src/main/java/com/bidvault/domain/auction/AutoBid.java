package com.bidvault.domain.auction;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Lớp AutoBid — cấu hình đặt giá tự động của một Bidder trong một phiên đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see AuctionManager#processAutoBids(String, double)
 */
public class AutoBid implements Serializable {

    /** Hằng số phiên bản serialization. */
    private static final long serialVersionUID = 1L;

    /** ID Bidder chủ sở hữu AutoBid. Bất biến sau khi tạo. */
    private final String bidderId;

    /** ID phiên đấu giá mục tiêu. Bất biến sau khi tạo. */
    private final String auctionId;

    /**
     * Giới hạn giá tối đa chấp nhận trả. Hệ thống sẽ KHÔNG đặt vượt ngưỡng này.
     */
    private final double maxBid;

    /** Bước tăng giá tối thiểu mỗi lần Auto-Bid đặt: {@code nextBid = currentPrice + increment}. */
    private final double increment;

    /**
     * Thời điểm AutoBid được đăng ký.
     * Dùng để phân giải xung đột: AutoBid đăng ký trước được ưu tiên.
     */
    private final LocalDateTime createdAt;

    /**
     * Trạng thái hoạt động. {@code volatile} vì nhiều thread có thể kiểm tra và cập nhật.
     * Bị đặt thành {@code false} khi giá vượt maxBid hoặc Bidder hủy.
     */
    private volatile boolean isActive;

    /**
     * Tạo AutoBid mới — mặc định đang hoạt động.
     *
     * @param bidderId  ID Bidder sở hữu — không được null
     * @param auctionId ID phiên đấu giá mục tiêu — không được null
     * @param maxBid    Giá tối đa chấp nhận trả
     * @param increment Bước tăng giá mỗi lần — phải > 0
     */
    public AutoBid(String bidderId, String auctionId, double maxBid, double increment) {
        this.bidderId  = bidderId;
        this.auctionId = auctionId;
        this.maxBid    = maxBid;
        this.increment = increment;
        this.createdAt = LocalDateTime.now();
        this.isActive  = true;
    }

    /**
     * Kiểm tra AutoBid có nên đặt giá tại mức giá hiện tại không.
     *
     * @param currentPrice Giá cao nhất hiện tại của phiên
     * @return {@code true} nếu nên đặt giá
     */
    public boolean shouldBid(double currentPrice) {
        return isActive && calculateNextBid(currentPrice) <= maxBid;
    }

    /**
     * Tính số tiền sẽ đặt ở lần Auto-Bid tiếp theo.
     * Công thức: {@code nextBid = currentPrice + increment}.
     *
     * @param currentPrice Giá cao nhất hiện tại của phiên
     * @return Số tiền sẽ đặt
     */
    public double calculateNextBid(double currentPrice) { return currentPrice + increment; }

    /**
     * Vô hiệu hóa AutoBid — sau khi gọi, {@link #shouldBid} luôn trả về {@code false}.
     * Thao tác không thể hoàn tác.
     */
    public void deactivate() { this.isActive = false; }

    /** @return ID Bidder chủ sở hữu. */
    public String getBidderId() { return bidderId; }

    /** @return ID phiên đấu giá mục tiêu. */
    public String getAuctionId() { return auctionId; }

    /** @return Giá tối đa chấp nhận trả. */
    public double getMaxBid() { return maxBid; }

    /** @return Bước tăng giá mỗi lần Auto-Bid đặt. */
    public double getIncrement() { return increment; }

    /** @return Thời điểm AutoBid được đăng ký (dùng để phân giải xung đột ưu tiên). */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /** @return {@code true} nếu AutoBid đang hoạt động. */
    public boolean isActive() { return isActive; }

    /** @return Chuỗi dạng {@code "AutoBid{bidderId='...', maxBid=..., isActive=...}"}. */
    @Override
    public String toString() {
        return "AutoBid{bidderId='" + bidderId + "', auctionId='" + auctionId
                + "', maxBid=" + maxBid + ", increment=" + increment + ", isActive=" + isActive + '}';
    }
}
