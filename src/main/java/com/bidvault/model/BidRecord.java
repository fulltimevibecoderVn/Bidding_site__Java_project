package com.bidvault.model;

import java.text.DecimalFormat;

/**
 * DTO {@code model.BidRecord} — đại diện cho một lượt đặt giá của user trong lịch sử.
 *
 * <p>Wrap dữ liệu từ bảng {@code bids} + {@code auctions} + {@code items}
 * thành object gọn để các Controller (đặc biệt {@code DashboardBidderController})
 * bind vào danh sách lịch sử đặt giá.</p>
 *
 * <p>Ngoài getter thuần túy, lớp cung cấp các phương thức tiện ích
 * (avatar, subtext, label trạng thái, CSS class) để FXML binding trực tiếp.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 */
public class BidRecord {

    /** ID phiên đấu giá mà lượt đặt giá này thuộc về. */
    private final String auctionId;

    /** Tên sản phẩm đang được đấu giá. */
    private final String itemName;

    /**
     * Danh mục sản phẩm dưới dạng chuỗi uppercase.
     * Giá trị hợp lệ: {@code "ELECTRONICS"}, {@code "ART"}, {@code "VEHICLE"}.
     * Mặc định {@code "OTHER"} nếu null.
     */
    private final String category;

    /** Số tiền người dùng đã đặt (VNĐ). */
    private final double myBid;

    /** Giá cao nhất hiện tại của phiên (VNĐ) — dùng để so sánh với {@code myBid}. */
    private final double currentPrice;

    /**
     * Trạng thái phiên đấu giá dưới dạng chuỗi uppercase.
     * Giá trị hợp lệ: {@code "RUNNING"}, {@code "OPEN"}, {@code "FINISHED"}, {@code "PAID"}, {@code "CANCELED"}.
     */
    private final String status;

    /** Thời điểm đặt giá, dạng chuỗi đã format để hiển thị trực tiếp. */
    private final String timestamp;

    /** Formatter dùng để hiển thị giá tiền dạng "{@code #,###}". */
    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    /**
     * Tạo BidRecord từ dữ liệu truy vấn cơ sở dữ liệu.
     *
     * @param auctionId    ID phiên đấu giá
     * @param itemName     Tên sản phẩm
     * @param category     Danh mục sản phẩm (uppercase), null sẽ được thay bằng "OTHER"
     * @param myBid        Số tiền người dùng đã đặt (VNĐ)
     * @param currentPrice Giá cao nhất hiện tại của phiên (VNĐ)
     * @param status       Trạng thái phiên, null sẽ được thay bằng "OPEN"
     * @param timestamp    Thời điểm đặt giá (chuỗi đã format)
     */
    public BidRecord(String auctionId, String itemName, String category,
                     double myBid, double currentPrice,
                     String status, String timestamp) {
        this.auctionId    = auctionId;
        this.itemName     = itemName;
        this.category     = category != null ? category : "OTHER";
        this.myBid        = myBid;
        this.currentPrice = currentPrice;
        this.status       = status != null ? status : "OPEN";
        this.timestamp    = timestamp;
    }

    /** @return ID phiên đấu giá. */
    public String getAuctionId()    { return auctionId; }
    /** @return Tên sản phẩm. */
    public String getItemName()     { return itemName; }
    /** @return Số tiền người dùng đã đặt (VNĐ). */
    public double getMyBid()        { return myBid; }
    /** @return Giá cao nhất hiện tại của phiên (VNĐ). */
    public double getCurrentPrice() { return currentPrice; }
    /** @return Trạng thái phiên (uppercase string). */
    public String getStatus()       { return status; }
    /** @return Thời điểm đặt giá (chuỗi đã format). */
    public String getTimestamp()    { return timestamp; }

    /**
     * Tạo stub {@link Auction} chỉ chứa đủ thông tin để navigate sang BiddingRoom.
     *
     * <p>Data đầy đủ sẽ được load lại trong {@code BiddingRoomController}.</p>
     *
     * @return Auction stub với auctionId, itemName, currentPrice
     */
    public Auction getAuction() {
        return new Auction(auctionId, null, currentPrice, currentPrice,
                null, null, 0, null,
                itemName, null, null, null);
    }

    /**
     * CSS class cho avatar màu (ô vuông bên trái mỗi row lịch sử).
     *
     * @return Ví dụ: "cat-blue", "cat-purple", "cat-green"
     */
    public String getCategoryAvStyle() {
        return switch (category.toUpperCase()) {
            case "ELECTRONICS" -> "cat-blue";
            case "ART"         -> "cat-purple";
            case "VEHICLE"     -> "cat-green";
            default            -> "cat-blue";
        };
    }

    /**
     * 1-2 chữ cái đầu tên sản phẩm để hiển thị trong avatar.
     *
     * <p>Ví dụ: "iPhone 15 Pro" → "IP", "Toyota Camry" → "TC".</p>
     *
     * @return Chuỗi 1-2 ký tự uppercase, hoặc "?" nếu tên trống
     */
    public String getItemInitial() {
        if (itemName == null || itemName.isBlank()) return "?";
        String[] parts = itemName.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].charAt(0) + "" + parts[1].charAt(0)).toUpperCase();
    }

    /**
     * Dòng phụ mô tả kết quả đặt giá của người dùng.
     *
     * @return Ví dụ: "Bạn đang dẫn đầu", "Bị vượt qua — 32.500.000đ", "Bạn đã thắng"
     */
    public String getSubtext() {
        if ("FINISHED".equals(status) || "PAID".equals(status))
            return myBid >= currentPrice ? "Bạn đã thắng" : "Bạn không thắng";
        if ("CANCELED".equals(status)) return "Phiên đã hủy";
        return myBid >= currentPrice ? "Bạn đang dẫn đầu"
                : "Bị vượt qua — " + FMT.format((long) currentPrice) + "đ";
    }

    /**
     * Số tiền người dùng đã đặt, đã format.
     *
     * @return Ví dụ: "15.000.000đ"
     */
    public String formatAmount() { return FMT.format((long) myBid) + "đ"; }

    /**
     * Nhãn trạng thái rút gọn để hiển thị trên pill.
     *
     * @return Ví dụ: "LIVE", "Sắp mở", "KT", "Hủy"
     */
    public String getStatusLabel() {
        return switch (status.toUpperCase()) {
            case "RUNNING"           -> "LIVE";
            case "OPEN"              -> "Sắp mở";
            case "FINISHED", "PAID"  -> "KT";
            case "CANCELED"          -> "Hủy";
            default                  -> status;
        };
    }

    /**
     * CSS class cho pill trạng thái (màu sắc).
     *
     * @return Ví dụ: "green", "blue", "gray", "red"
     */
    public String getStatusStyle() {
        return switch (status.toUpperCase()) {
            case "RUNNING"           -> "green";
            case "OPEN"              -> "blue";
            case "FINISHED", "PAID"  -> "gray";
            case "CANCELED"          -> "red";
            default                  -> "gray";
        };
    }
}
