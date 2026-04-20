/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package BAITAPLON;

/**
 *
 * @author Admin
 */
import java.time.LocalDateTime;

public class AutoBid {
    private String bidderId;
    private String auctionId;
    private double maxBid;
    private double increment;
    private LocalDateTime createdAt;
    private boolean isActive;

    public AutoBid(String bidderId, String auctionId, double maxBid, double increment) {
        this.bidderId = bidderId;
        this.auctionId = auctionId;
        this.maxBid = maxBid;
        this.increment = increment;
        this.createdAt = LocalDateTime.now();
        this.isActive = true;
    }

    public boolean shouldBid(double currentPrice) {
        return isActive && (currentPrice + increment <= maxBid);
    }

    public double calculateNextBid(double currentPrice) {
        if (!shouldBid(currentPrice)) {
            return -1;
        }
        return currentPrice + increment;
    }

    public double getMaxBid() { return maxBid; }
    public double getIncrement() { return increment; }
    public boolean isActive() { return isActive; }
    public String getBidderId() { return bidderId; }
    public String getAuctionId() { return auctionId; }

    public void deactivate() {
        this.isActive = false;
    }
}
