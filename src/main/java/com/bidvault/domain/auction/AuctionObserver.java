package com.bidvault.domain.auction;

public interface AuctionObserver {

    void onBidPlaced(BidEvent event);

    void onAuctionStatusChanged(Auction auction, AuctionStatus newStatus);

    void onAuctionExtended(Auction auction, int extraSeconds);
}
