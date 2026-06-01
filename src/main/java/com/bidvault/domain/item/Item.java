package com.bidvault.domain.item;

import com.bidvault.domain.base.Entity;

public abstract class Item extends Entity {

    protected String name;

    protected String description;

    protected double startPrice;

    protected String sellerId;

    protected ItemCategory category;

    protected String imageUrl;

    public Item(String id, String name, double startPrice) {
        super(id);

        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Tên sản phẩm không được để trống!");

        if (startPrice <= 0)
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0!");

        this.name       = name;
        this.startPrice = startPrice;
        this.category   = ItemCategory.OTHER;
    }

    @Override
    public abstract void printInfo();

    public abstract String getSpecificDetails();

    public String getName() { return name; }

    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }

    public void setDescription(String description) { this.description = description; markUpdated(); }

    public double getStartPrice() { return startPrice; }

    public void setStartPrice(double price) { this.startPrice = price; }

    public String getSellerId() { return sellerId; }

    public void setSellerId(String sellerId) { this.sellerId = sellerId; markUpdated(); }

    public ItemCategory getCategory() { return category; }

    public String getImageUrl() { return imageUrl; }

    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; markUpdated(); }

    @Override
    public String toString() {
        return "Item{id='" + id + "', name='" + name + "', startPrice=" + startPrice + '}';
    }
}
