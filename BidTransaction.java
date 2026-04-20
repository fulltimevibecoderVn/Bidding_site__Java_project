/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package BAITAPLON;

/**
 *
 * @author Admin
 */
import BAITAPLON.Enum.BidType;
import java.time.LocalDateTime;

import java.time.LocalDateTime;
import java.util.UUID;

public class BidTransaction {
    private String id;
    private String auctionId;
    private String bidderId;
    private double amount;
    private LocalDateTime timestamp;
    private BidType bidType;
    private boolean isWinning;

    public BidTransaction(String id, String auctionId, String bidderId, double amount, BidType bidType) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amount = amount;
        this.bidType = bidType;
        this.timestamp = LocalDateTime.now();
        this.isWinning = true; 
    }

    public String getAuctionId() { return auctionId; }
    public String getBidderId() { return bidderId; }
    public double getAmount() { return amount; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public BidType getBidType() { return bidType; }
    public boolean isWinning() { return isWinning; }

    public void setWinning(boolean isWinning) {
        this.isWinning = isWinning;
    }

    public void printInfo() {
        System.out.printf("[%s] Người dùng %s đặt %.2f (Loại: %s) - Thắng: %b%n", 
            timestamp, bidderId, amount, bidType, isWinning);
    }
}