package com.bidvault.model;

public class BidRecord {

    public Auction getAuction() { return new Auction(); }

    public String getCategoryAvStyle() { return "cat-blue"; }

    public String getItemInitial() { return "SP"; }

    public String getItemName() { return "Sản phẩm"; }

    public String getSubtext() { return "Bạn đang dẫn đầu"; }

    public String formatAmount() { return "2.000.000đ"; }

    public String getStatusLabel() { return "LIVE"; }

    public String getStatusStyle() { return "green"; }
}