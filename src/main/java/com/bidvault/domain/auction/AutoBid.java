package com.bidvault.domain.auction;

import java.io.Serializable;
import java.time.LocalDateTime;

public class AutoBid implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String bidderId;

    private final String auctionId;

    private final double maxBid;

    private final double increment;

    private final LocalDateTime createdAt;

    private volatile boolean isActive;

    public AutoBid(String bidderId, String auctionId, double maxBid, double increment) {
        this.bidderId  = bidderId;
        this.auctionId = auctionId;
        this.maxBid    = maxBid;
        this.increment = increment;
        this.createdAt = LocalDateTime.now();
        this.isActive  = true;
    }

    public boolean shouldBid(double currentPrice) {
        return isActive && calculateNextBid(currentPrice) <= maxBid;
    }

    public double calculateNextBid(double currentPrice) { return currentPrice + increment; }

    public void deactivate() { this.isActive = false; }

    public String getBidderId() { return bidderId; }

    public String getAuctionId() { return auctionId; }

    public double getMaxBid() { return maxBid; }

    public double getIncrement() { return increment; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public boolean isActive() { return isActive; }

    @Override
    public String toString() {
        return "AutoBid{bidderId='" + bidderId + "', auctionId='" + auctionId
                + "', maxBid=" + maxBid + ", increment=" + increment + ", isActive=" + isActive + '}';
    }
}
