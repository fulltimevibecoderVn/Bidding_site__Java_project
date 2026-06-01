package com.bidvault.domain.auction;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

public class BidEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String auctionId;

    private final BidTransaction transaction;

    private final double previousPrice;

    private final double newPrice;

    private final LocalDateTime timestamp;

    public BidEvent(String auctionId, BidTransaction transaction,
                    double previousPrice, double newPrice) {
        this.auctionId     = auctionId;
        this.transaction   = transaction;
        this.previousPrice = previousPrice;
        this.newPrice      = newPrice;
        this.timestamp     = LocalDateTime.now();
    }

    public String getAuctionId() { return auctionId; }

    public BidTransaction getTransaction() { return transaction; }

    public double getPreviousPrice() { return previousPrice; }

    public double getNewPrice() { return newPrice; }

    public LocalDateTime getTimestamp() { return timestamp; }

    public double getPriceIncrease() { return newPrice - previousPrice; }

    @Override
    public String toString() {
        return "BidEvent{auctionId='" + auctionId + '\''
                + ", newPrice=" + newPrice
                + ", previousPrice=" + previousPrice
                + ", timestamp=" + timestamp + '}';
    }
}
