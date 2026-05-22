package com.bidvault.model;

import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.ITEM_HIERACHY.ItemCategory;

import java.io.Serial;
import java.io.Serializable;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.Duration;

/**
 * model.Auction — DTO dùng trong UI layer.
 *
 * Gộp dữ liệu từ AUCTION_CORE.Auction + ITEM_HIERACHY.Item
 * thành một object gọn để các Controller dễ dùng.
 */
public class Auction implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // ── Dữ liệu auction ─────────────────────────────────────────
    private final String auctionId;
    private final String itemId;
    private final double currentPrice;
    private final double startPrice;
    private final AuctionStatus status;
    private final LocalDateTime endTime;
    private final int bidCount;
    private final String currentWinnerId;

    // ── Dữ liệu item ────────────────────────────────────────────
    private final String itemName;
    private final ItemCategory category;
    private final String sellerId;
    private final String sellerName;
    private String itemDescription = "";

    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    public Auction(String auctionId, String itemId,
                   double currentPrice, double startPrice,
                   AuctionStatus status, LocalDateTime endTime,
                   int bidCount, String currentWinnerId,
                   String itemName, ItemCategory category,
                   String sellerId, String sellerName) {
        this.auctionId       = auctionId;
        this.itemId          = itemId;
        this.currentPrice    = currentPrice;
        this.startPrice      = startPrice;
        this.status          = status;
        this.endTime         = endTime;
        this.bidCount        = bidCount;
        this.currentWinnerId = currentWinnerId;
        this.itemName        = itemName;
        this.category        = category;
        this.sellerId        = sellerId;
        this.sellerName      = sellerName;
    }

    // ── Getters cơ bản ───────────────────────────────────────────
    public String getId()               { return auctionId; }
    public String getAuctionId()        { return auctionId; }
    public String getItemId()           { return itemId; }
    public double getCurrentPriceRaw()  { return currentPrice; }
    public double getStartPrice()       { return startPrice; }
    public AuctionStatus getStatus()    { return status; }
    public LocalDateTime getEndTime()   { return endTime; }
    public int getBidCount()            { return bidCount; }
    public String getCurrentWinnerId()  { return currentWinnerId; }
    public String getItemName()         { return itemName; }
    public ItemCategory getCategory()   { return category; }
    public String getSellerId()         { return sellerId; }
    public String getSellerName()       { return sellerName; }
    public String getItemDescription()  { return itemDescription != null ? itemDescription : ""; }
    public void   setItemDescription(String d) { this.itemDescription = d != null ? d : ""; }

    // ── Methods mà DashboardBidderController gọi ────────────────

    /** Nhãn danh mục hiển thị trên badge */
    public String getCategoryLabel() {
        if (category == null) return "Khác";
        return switch (category) {
            case ELECTRONICS -> "Điện tử";
            case ART         -> "Nghệ thuật";
            case VEHICLE     -> "Xe";
            default          -> "Khác";
        };
    }

    /** CSS class cho màu badge danh mục */
    public String getCategoryStyle() {
        if (category == null) return "cat-blue";
        return switch (category) {
            case ELECTRONICS -> "cat-blue";
            case ART         -> "cat-purple";
            case VEHICLE     -> "cat-green";
            default          -> "cat-blue";
        };
    }

    /** CSS class cho filter chip trong DashboardBidderController (cat-elec / cat-art / cat-veh) */
    public String getCategoryFilterKey() {
        if (category == null) return "other";
        return switch (category) {
            case ELECTRONICS -> "cat-elec";
            case ART         -> "cat-art";
            case VEHICLE     -> "cat-veh";
            default          -> "other";
        };
    }

    /** Giá hiện tại đã format: "32.500.000đ" */
    public String formatCurrentPrice() {
        return FMT.format((long) currentPrice) + "đ";
    }

    /** Giá khởi điểm đã format */
    public String formatStartPrice() {
        return FMT.format((long) startPrice) + "đ";
    }

    /**
     * Tỷ lệ thời gian đã trôi qua (0.0 = mới bắt đầu, 1.0 = sắp hết).
     * Controller dùng để vẽ thanh đếm ngược.
     */
    public double getTimeRemainingRatio() {
        if (endTime == null) return 0.5;
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(endTime)) return 1.0;

        // Giả sử mỗi phiên kéo dài 24h, tính % đã trôi qua
        Duration total     = Duration.ofHours(24);
        Duration remaining = Duration.between(now, endTime);
        if (remaining.isNegative()) return 1.0;

        double ratio = 1.0 - (double) remaining.toSeconds() / total.toSeconds();
        return Math.max(0.0, Math.min(1.0, ratio));
    }

    /** Thời gian còn lại dạng "2g 30p" hoặc "45p" */
    public String formatTimeRemaining() {
        if (endTime == null) return "--";
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(endTime)) return "Kết thúc";

        Duration remaining = Duration.between(now, endTime);
        long hours   = remaining.toHours();
        long minutes = remaining.toMinutesPart();

        if (hours > 0) return hours + "g " + minutes + "p";
        if (minutes > 0) return minutes + "p";
        return remaining.toSecondsPart() + "s";
    }

    /** Label trạng thái: "● Live", "Sắp mở", "Kết thúc" */
    public String getStatusLabel() {
        if (status == null) return "";
        return switch (status) {
            case RUNNING  -> "● Live";
            case OPEN     -> "Sắp mở";
            case FINISHED -> "Kết thúc";
            case PAID     -> "Đã bán";
            case CANCELED -> "Đã hủy";
        };
    }

    /** CSS class cho pill trạng thái */
    public String getStatusStyle() {
        if (status == null) return "sp-open";
        return switch (status) {
            case RUNNING  -> "sp-live";
            case OPEN     -> "sp-open";
            case FINISHED -> "sp-fin";
            case PAID     -> "sp-fin";
            case CANCELED -> "sp-can";
        };
    }

    public boolean isLive() {
        return status == AuctionStatus.RUNNING;
    }

    public boolean isFinished() {
        return status == AuctionStatus.FINISHED || status == AuctionStatus.PAID
                || status == AuctionStatus.CANCELED;
    }

    public boolean isOpen() {
        return status == AuctionStatus.OPEN;
    }
}