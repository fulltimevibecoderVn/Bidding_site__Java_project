package com.bidvault.ITEM_HIERACHY;

import com.bidvault.abstract_base_cases.Entity;

/**
 * Lớp trừu tượng Item — đại diện cho một sản phẩm được đưa ra đấu giá.
 *
 * <p>Kế thừa từ {@link Entity} và là lớp cha của các loại sản phẩm cụ thể:</p>
 * <pre>
 *   Entity → Item (abstract)
 *                 ├─ Electronics
 *                 ├─ Art
 *                 └─ Vehicle
 * </pre>
 *
 * <p><b>Áp dụng Abstraction:</b> Định nghĩa giao diện chung ({@link #printInfo()},
 * {@link #getSpecificDetails()}) mà mọi loại sản phẩm phải cài đặt theo cách riêng.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Electronics
 * @see Art
 * @see Vehicle
 */
public abstract class Item extends Entity {

    /** Tên sản phẩm, ví dụ: "iPhone 15 Pro", "Tranh sơn dầu hoa sen". */
    protected String name;

    /** Mô tả chi tiết về tình trạng, xuất xứ và đặc điểm của sản phẩm. */
    protected String description;

    /**
     * Giá khởi điểm của phiên đấu giá (đơn vị: VNĐ).
     * Người đặt giá đầu tiên phải đặt ít nhất bằng giá này.
     */
    protected double startPrice;

    /** ID của {@link com.bidvault.USER_HIERACHY.Seller} sở hữu sản phẩm này. */
    protected String sellerId;

    /** Danh mục sản phẩm, xác định kiểu con tương ứng. */
    protected ItemCategory category;

    /** URL ảnh minh họa sản phẩm (có thể null nếu chưa upload). */
    protected String imageUrl;

    /**
     * Tạo Item với id, tên và giá khởi điểm.
     *
     * @param id         Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param name       Tên sản phẩm — không được null hoặc rỗng.
     * @param startPrice Giá khởi điểm — phải lớn hơn 0.
     * @throws IllegalArgumentException nếu name rỗng hoặc startPrice <= 0.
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

    /**
     * In thông tin tổng quan của sản phẩm.
     * Mỗi lớp con phải override để in thêm thông tin đặc thù.
     */
    @Override
    public abstract void printInfo();

    /**
     * Trả về chuỗi mô tả các thuộc tính đặc thù của từng loại sản phẩm.
     *
     * <p>Ví dụ Electronics: {@code "Brand: Apple | Model: iPhone 15 | Warranty: 12 months"}</p>
     *
     * @return Chuỗi thông tin đặc thù của loại sản phẩm.
     */
    public abstract String getSpecificDetails();

    /** @return Tên sản phẩm. */
    public String getName() { return name; }

    /**
     * Cập nhật tên sản phẩm.
     * @param name Tên mới.
     */
    public void setName(String name) { this.name = name; }

    /** @return Mô tả sản phẩm, có thể null. */
    public String getDescription() { return description; }

    /**
     * Cập nhật mô tả sản phẩm.
     * @param description Mô tả mới.
     */
    public void setDescription(String description) { this.description = description; markUpdated(); }

    /** @return Giá khởi điểm của phiên đấu giá (VNĐ). */
    public double getStartPrice() { return startPrice; }

    /**
     * Cập nhật giá khởi điểm.
     * @param price Giá mới — phải lớn hơn 0.
     */
    public void setStartPrice(double price) { this.startPrice = price; }

    /** @return ID của Seller sở hữu sản phẩm. */
    public String getSellerId() { return sellerId; }

    /**
     * Gán người bán cho sản phẩm này.
     * @param sellerId ID của Seller.
     */
    public void setSellerId(String sellerId) { this.sellerId = sellerId; markUpdated(); }

    /** @return Danh mục sản phẩm ({@link ItemCategory}). */
    public ItemCategory getCategory() { return category; }

    /** @return URL ảnh sản phẩm, có thể null. */
    public String getImageUrl() { return imageUrl; }

    /**
     * Cập nhật URL ảnh sản phẩm.
     * @param imageUrl Đường dẫn URL mới.
     */
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; markUpdated(); }

    /** @return Chuỗi dạng {@code "Item{id='...', name='...', startPrice=...}"}. */
    @Override
    public String toString() {
        return "Item{id='" + id + "', name='" + name + "', startPrice=" + startPrice + '}';
    }
}
