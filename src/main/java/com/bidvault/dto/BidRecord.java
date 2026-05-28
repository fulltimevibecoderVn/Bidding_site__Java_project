package com.bidvault.dto;

import java.text.DecimalFormat;

/**
 * DTO {@code dto.BidRecord} — đại diện cho một lượt đặt giá của user trong lịch sử.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class BidRecord {

    private final String auctionId;
    private final String itemName;
    private final String category;
    private final double myBid;
    private final double currentPrice;
    private final String status;
    private final String timestamp;

    private static final DecimalFormat FMT = new DecimalFormat("#,###");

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

    public String getAuctionId()    { return auctionId; }
    public String getItemName()     { return itemName; }
    public double getMyBid()        { return myBid; }
    public double getCurrentPrice() { return currentPrice; }
    public String getStatus()       { return status; }
    public String getTimestamp()    { return timestamp; }

    public Auction getAuction() {
        return new Auction(auctionId, null, currentPrice, currentPrice,
                null, null, 0, null,
                itemName, null, null, null);
    }

    public String getCategoryAvStyle() {
        return switch (category.toUpperCase()) {
            case "ELECTRONICS" -> "cat-blue";
            case "ART"         -> "cat-purple";
            case "VEHICLE"     -> "cat-green";
            default            -> "cat-blue";
        };
    }

    public String getItemInitial() {
        if (itemName == null || itemName.isBlank()) return "?";
        String[] parts = itemName.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].charAt(0) + "" + parts[1].charAt(0)).toUpperCase();
    }

    public String getSubtext() {
        if ("FINISHED".equals(status) || "PAID".equals(status))
            return myBid >= currentPrice ? "Bạn đã thắng" : "Bạn không thắng";
        if ("CANCELED".equals(status)) return "Phiên đã hủy";
        return myBid >= currentPrice ? "Bạn đang dẫn đầu"
                : "Bị vượt qua — " + FMT.format((long) currentPrice) + "đ";
    }

    public String formatAmount() { return FMT.format((long) myBid) + "đ"; }

    public String getStatusLabel() {
        return switch (status.toUpperCase()) {
            case "RUNNING"           -> "LIVE";
            case "OPEN"              -> "Sắp mở";
            case "FINISHED", "PAID"  -> "KT";
            case "CANCELED"          -> "Hủy";
            default                  -> status;
        };
    }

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
