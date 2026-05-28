package com.bidvault.domain.item;

import com.bidvault.domain.base.Entity;

/**
 * Lớp trừu tượng Item — đại diện cho một sản phẩm được đưa ra đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Electronics
 * @see Art
 * @see Vehicle
 */
public abstract class Item extends Entity {

    /** Tên sản phẩm. */
    protected String name;

    /** Mô tả chi tiết. */
    protected String description;

    /** Giá khởi điểm của phiên đấu giá (đơn vị: VNĐ). */
    protected double startPrice;

    /** ID của Seller sở hữu sản phẩm này. */
    protected String sellerId;

    /** Danh mục sản phẩm. */
    protected ItemCategory category;

    /** URL ảnh minh họa sản phẩm. */
    protected String imageUrl;

    /**
     * Tạo Item với id, tên và giá khởi điểm.
     *
     * @param id         Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param name       Tên sản phẩm — không được null hoặc rỗng.
     * @param startPrice Giá khởi điểm — phải lớn hơn 0.
     */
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

    /** @return Tên sản phẩm. */
    public String getName() { return name; }

    public void setName(String name) { this.name = name; }

    /** @return Mô tả sản phẩm, có thể null. */
    public String getDescription() { return description; }

    public void setDescription(String description) { this.description = description; markUpdated(); }

    /** @return Giá khởi điểm của phiên đấu giá (VNĐ). */
    public double getStartPrice() { return startPrice; }

    public void setStartPrice(double price) { this.startPrice = price; }

    /** @return ID của Seller sở hữu sản phẩm. */
    public String getSellerId() { return sellerId; }

    public void setSellerId(String sellerId) { this.sellerId = sellerId; markUpdated(); }

    /** @return Danh mục sản phẩm ({@link ItemCategory}). */
    public ItemCategory getCategory() { return category; }

    /** @return URL ảnh sản phẩm, có thể null. */
    public String getImageUrl() { return imageUrl; }

    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; markUpdated(); }

    @Override
    public String toString() {
        return "Item{id='" + id + "', name='" + name + "', startPrice=" + startPrice + '}';
    }
}
