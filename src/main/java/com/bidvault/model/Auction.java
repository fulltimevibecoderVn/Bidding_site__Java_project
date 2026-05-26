package com.bidvault.model;

import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.ITEM_HIERACHY.ItemCategory;

import java.io.Serial;
import java.io.Serializable;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.Duration;

/**
 * DTO {@code model.Auction} — đối tượng truyền dữ liệu dùng trong tầng UI (JavaFX controllers).
 *
 * <p>Gộp dữ liệu từ {@code AUCTION_CORE.Auction} + {@code ITEM_HIERACHY.Item}
 * thành một object gọn để các Controller dễ bind vào TableView, ListView, Card.</p>
 *
 * <p>Ngoài các getter thuần túy, lớp còn cung cấp các phương thức tiện ích trả về
 * chuỗi đã format (giá tiền, thời gian) và CSS class (màu badge, pill trạng thái)
 * để FXML binding trực tiếp không cần xử lý thêm trong controller.</p>
 *
 * <p>Implements {@link Serializable} để truyền qua Socket từ Server → Client.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Auction implements Serializable {

    /** Hằng số phiên bản serialization. */
    @Serial
    private static final long serialVersionUID = 1L;

    /** ID phiên đấu giá (UUID). */
    private final String auctionId;

    /** ID sản phẩm đang được đấu giá. */
    private final String itemId;

    /** Giá cao nhất hiện tại (VNĐ). */
    private final double currentPrice;

    /** Giá khởi điểm của phiên (VNĐ). */
    private final double startPrice;

    /** Trạng thái phiên đấu giá. */
    private final AuctionStatus status;

    /** Thời điểm kết thúc phiên đấu giá. */
    private final LocalDateTime endTime;

    /** Tổng số lượt đặt giá đã xảy ra trong phiên. */
    private final int bidCount;

    /** ID người đang dẫn đầu (null nếu chưa có ai đặt giá). */
    private final String currentWinnerId;

    /** Tên sản phẩm đang được đấu giá. */
    private final String itemName;

    /** Danh mục sản phẩm (ELECTRONICS, ART, VEHICLE). */
    private final ItemCategory category;

    /** ID người bán sở hữu sản phẩm. */
    private final String sellerId;

    /** Tên hiển thị của người bán. */
    private final String sellerName;

    /** Mô tả chi tiết sản phẩm; mặc định rỗng, có thể được set sau khi khởi tạo. */
    private String itemDescription = "";

    /** Formatter dùng để hiển thị giá tiền dạng "{@code #,###}". */
    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    /**
     * Tạo DTO Auction với toàn bộ thông tin cần thiết để hiển thị trên UI.
     *
     * @param auctionId       ID phiên đấu giá
     * @param itemId          ID sản phẩm
     * @param currentPrice    Giá cao nhất hiện tại (VNĐ)
     * @param startPrice      Giá khởi điểm (VNĐ)
     * @param status          Trạng thái phiên
     * @param endTime         Thời điểm kết thúc
     * @param bidCount        Tổng số lượt đặt giá
     * @param currentWinnerId ID người đang dẫn đầu, có thể null
     * @param itemName        Tên sản phẩm
     * @param category        Danh mục sản phẩm
     * @param sellerId        ID người bán
     * @param sellerName      Tên người bán
     */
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

    /** @return ID phiên đấu giá. */
    public String getId()               { return auctionId; }
    /** @return ID phiên đấu giá (alias của {@link #getId()}). */
    public String getAuctionId()        { return auctionId; }
    /** @return ID sản phẩm. */
    public String getItemId()           { return itemId; }
    /** @return Giá cao nhất hiện tại (VNĐ), chưa format. */
    public double getCurrentPriceRaw()  { return currentPrice; }
    /** @return Giá khởi điểm (VNĐ). */
    public double getStartPrice()       { return startPrice; }
    /** @return Trạng thái phiên đấu giá. */
    public AuctionStatus getStatus()    { return status; }
    /** @return Thời điểm kết thúc phiên. */
    public LocalDateTime getEndTime()   { return endTime; }
    /** @return Tổng số lượt đặt giá. */
    public int getBidCount()            { return bidCount; }
    /** @return ID người đang dẫn đầu, có thể null. */
    public String getCurrentWinnerId()  { return currentWinnerId; }
    /** @return Tên sản phẩm. */
    public String getItemName()         { return itemName; }
    /** @return Danh mục sản phẩm. */
    public ItemCategory getCategory()   { return category; }
    /** @return ID người bán. */
    public String getSellerId()         { return sellerId; }
    /** @return Tên người bán. */
    public String getSellerName()       { return sellerName; }
    /** @return Mô tả sản phẩm, không bao giờ null (trả về chuỗi rỗng nếu chưa set). */
    public String getItemDescription()  { return itemDescription != null ? itemDescription : ""; }

    /**
     * Gán mô tả chi tiết sản phẩm.
     *
     * @param d Mô tả mới, null được chấp nhận và sẽ được lưu thành chuỗi rỗng
     */
    public void setItemDescription(String d) { this.itemDescription = d != null ? d : ""; }

    /**
     * Nhãn danh mục hiển thị trên badge tiếng Việt.
     *
     * @return Ví dụ: "Điện tử", "Nghệ thuật", "Xe", "Khác"
     */
    public String getCategoryLabel() {
        if (category == null) return "Khác";
        return switch (category) {
            case ELECTRONICS -> "Điện tử";
            case ART         -> "Nghệ thuật";
            case VEHICLE     -> "Xe";
            default          -> "Khác";
        };
    }

    /**
     * CSS class cho màu badge danh mục (dùng trong FXML styleClass).
     *
     * @return Ví dụ: "cat-blue", "cat-purple", "cat-green"
     */
    public String getCategoryStyle() {
        if (category == null) return "cat-blue";
        return switch (category) {
            case ELECTRONICS -> "cat-blue";
            case ART         -> "cat-purple";
            case VEHICLE     -> "cat-green";
            default          -> "cat-blue";
        };
    }

    /**
     * CSS filter-key cho filter chip trong DashboardBidderController.
     *
     * @return Ví dụ: "cat-elec", "cat-art", "cat-veh", "other"
     */
    public String getCategoryFilterKey() {
        if (category == null) return "other";
        return switch (category) {
            case ELECTRONICS -> "cat-elec";
            case ART         -> "cat-art";
            case VEHICLE     -> "cat-veh";
            default          -> "other";
        };
    }

    /**
     * Giá hiện tại đã format theo định dạng tiền Việt.
     *
     * @return Ví dụ: "32.500.000đ"
     */
    public String formatCurrentPrice() { return FMT.format((long) currentPrice) + "đ"; }

    /**
     * Giá khởi điểm đã format.
     *
     * @return Ví dụ: "10.000.000đ"
     */
    public String formatStartPrice() { return FMT.format((long) startPrice) + "đ"; }

    /**
     * Tỷ lệ thời gian đã trôi qua trong phiên (0.0 = mới bắt đầu, 1.0 = sắp hết).
     *
     * <p>Controller dùng để vẽ thanh đếm ngược. Giả sử mỗi phiên kéo dài 24 giờ.</p>
     *
     * @return Giá trị trong khoảng [0.0, 1.0]
     */
    public double getTimeRemainingRatio() {
        if (endTime == null) return 0.5;
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(endTime)) return 1.0;

        Duration total     = Duration.ofHours(24);
        Duration remaining = Duration.between(now, endTime);
        if (remaining.isNegative()) return 1.0;

        double ratio = 1.0 - (double) remaining.toSeconds() / total.toSeconds();
        return Math.max(0.0, Math.min(1.0, ratio));
    }

    /**
     * Thời gian còn lại dạng rút gọn.
     *
     * @return Ví dụ: "2g 30p", "45p", "30s", "Kết thúc", "--"
     */
    public String formatTimeRemaining() {
        if (endTime == null) return "--";
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(endTime)) return "Kết thúc";

        Duration remaining = Duration.between(now, endTime);
        long hours   = remaining.toHours();
        long minutes = remaining.toMinutesPart();

        if (hours > 0)   return hours + "g " + minutes + "p";
        if (minutes > 0) return minutes + "p";
        return remaining.toSecondsPart() + "s";
    }

    /**
     * Label trạng thái ngắn gọn cho pill hiển thị.
     *
     * @return Ví dụ: "● Live", "Sắp mở", "Kết thúc", "Đã bán", "Đã hủy"
     */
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

    /**
     * CSS class cho pill trạng thái (dùng trong FXML styleClass).
     *
     * @return Ví dụ: "sp-live", "sp-open", "sp-fin", "sp-can"
     */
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

    /** @return {@code true} nếu phiên đang diễn ra (RUNNING). */
    public boolean isLive() { return status == AuctionStatus.RUNNING; }

    /** @return {@code true} nếu phiên đã kết thúc (FINISHED, PAID, hoặc CANCELED). */
    public boolean isFinished() {
        return status == AuctionStatus.FINISHED || status == AuctionStatus.PAID
                || status == AuctionStatus.CANCELED;
    }

    /** @return {@code true} nếu phiên đang mở đăng ký nhưng chưa bắt đầu (OPEN). */
    public boolean isOpen() { return status == AuctionStatus.OPEN; }
}
