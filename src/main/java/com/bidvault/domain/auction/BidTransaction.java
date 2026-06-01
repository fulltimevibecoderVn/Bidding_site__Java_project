package com.bidvault.domain.auction;

import com.bidvault.domain.base.Entity;

import java.time.LocalDateTime;

public class BidTransaction extends Entity {

    private final String auctionId;

    private final String bidderId;

    private final double amount;

    private final LocalDateTime timestamp;

    private final BidType bidType;

    private volatile boolean isWinning;

    public BidTransaction(String auctionId, String bidderId, double amount) {
        super();
        this.auctionId = auctionId;
        this.bidderId  = bidderId;
        this.amount    = amount;
        this.timestamp = LocalDateTime.now();
        this.bidType   = BidType.MANUAL;
        this.isWinning = false;
    }

    public BidTransaction(String auctionId, String bidderId, double amount, BidType bidType) {
        super();
        this.auctionId = auctionId;
        this.bidderId  = bidderId;
        this.amount    = amount;
        this.timestamp = LocalDateTime.now();
        this.bidType   = bidType;
        this.isWinning = false;
    }

    public String getAuctionId() { return auctionId; }

    public String getBidderId() { return bidderId; }

    public double getAmount() { return amount; }

    public LocalDateTime getTimestamp() { return timestamp; }

    public BidType getBidType() { return bidType; }

    public boolean isWinning() { return isWinning; }

    public void setWinning(boolean isWinning) {
        this.isWinning = isWinning;
        markUpdated();
    }

    @Override
    public void printInfo() {
        System.out.println("BidTransaction{");
        System.out.println("  id        = " + getId());
        System.out.println("  auctionId = " + auctionId);
        System.out.println("  bidderId  = " + bidderId);
        System.out.printf( "  amount    = %.2f%n", amount);
        System.out.println("  timestamp = " + timestamp);
        System.out.println("  bidType   = " + bidType);
        System.out.println("  isWinning = " + isWinning);
        System.out.println("}");
    }

    @Override
    public String toString() {
        return "BidTransaction{bidderId='" + bidderId + "', amount=" + amount
                + ", bidType=" + bidType + ", isWinning=" + isWinning + ", timestamp=" + timestamp + '}';
    }
}
