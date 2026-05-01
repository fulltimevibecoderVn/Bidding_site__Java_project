package com.bidvault.model;

public class Auction {

    public String getCategoryLabel() { return "Điện tử"; }

    public String getCategoryStyle() { return "cat-blue"; }

    public String getItemName() { return "Sản phẩm mẫu"; }

    public String formatCurrentPrice() { return "1.000.000đ"; }

    public double getTimeRemainingRatio() { return 0.5; }

    public String formatTimeRemaining() { return "10m"; }
}