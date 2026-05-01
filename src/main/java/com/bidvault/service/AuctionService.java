package com.bidvault.service;

import com.bidvault.model.Auction;
import com.bidvault.model.BidRecord;

import java.util.ArrayList;
import java.util.List;

public class AuctionService {

    private static final AuctionService instance = new AuctionService();

    public static AuctionService getInstance() {
        return instance;
    }

    public List<Auction> getLiveAuctions(int n) {
        return new ArrayList<>();
    }

    public List<BidRecord> getMyRecentBids(String id, int n) {
        return new ArrayList<>();
    }

    public int getWinCount(String id) { return 0; }

    public int getActiveBidCount(String id) { return 0; }

    public int getWatchlistCount(String id) { return 0; }
}