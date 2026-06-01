package com.bidvault.domain.item;

import com.bidvault.domain.base.Entity;

/**
 * Lớp trừu tượng Item — đại diện cho một sản phẩm được đưa ra đấu giá.
 *
 * <p><b>OOP — Abstraction + Inheritance:</b>
 * Không thể tạo Item trực tiếp (abstract). Phải dùng lớp con cụ thể:
 * Electronics, Art, Vehicle. Mỗi lớp con bổ sung thuộc tính riêng nhưng
 * chia sẻ các thuộc tính chung định nghĩa ở đây.</p>
 *
 * <p><b>Lưu trữ trong DB:</b> Toàn bộ Item (dù Electronics/Art/Vehicle) đều
 * lưu trong 1 bảng {@code items} — dùng cột {@code category} để phân biệt loại.
 * Thông tin đặc thù (brand, artist, make) lưu vào cột {@code description}.</p>
 *
 * @see Electronics
 * @see Art
 * @see Vehicle
 */
public abstract class Item extends Entity {

    /** Tên sản phẩm — hiển thị chính trên giao diện. Không được rỗng. */
    protected String name;

    /**
     * Mô tả chi tiết sản phẩm.
     * Với Electronics: chứa thông tin brand/model/warranty/condition dạng chuỗi.
     * Với Art: chứa thông tin artist/year/medium.
     * Với Vehicle: chứa make/year/mileage/fuel.
     * Đây là cách ItemRepository serialize thông tin đặc thù vào 1 cột DB.
     */
    protected String description;

    /**
     * Giá khởi điểm của phiên đấu giá (đơn vị: VNĐ).
     * Phải > 0. Bidder không thể đặt giá thấp hơn hoặc bằng giá này khi phiên bắt đầu.
     */
    protected double startPrice;

    /**
     * ID của Seller sở hữu sản phẩm này.
     * Dùng String ID (không phải tham chiếu Seller) để tránh circular dependency.
     * Được set qua {@link #setSellerId(String)} sau khi tạo Item.
     */
    protected String sellerId;

    /**
     * Danh mục sản phẩm: ELECTRONICS / ART / VEHICLE / OTHER.
     * Được gán trong constructor của lớp con và dùng để filter trên giao diện.
     */
    protected ItemCategory category;

    /** URL ảnh minh họa sản phẩm — có thể null nếu chưa upload ảnh. */
    protected String imageUrl;

    /**
     * Constructor cơ bản — được gọi từ {@code super()} trong lớp con.
     *
     * <p>Validate tên và giá khởi điểm ngay tại đây để mọi lớp con đều được bảo vệ.</p>
     *
     * @param id         UUID của Item trong DB — null thì tự sinh mới
     * @param name       Tên sản phẩm — không được null/rỗng
     * @param startPrice Giá khởi điểm — phải > 0
     * @throws IllegalArgumentException nếu name rỗng hoặc startPrice <= 0
     */
    public Item(String id, String name, double startPrice) {
        super(id); // Gọi Entity(id): khởi tạo id, createdAt, updatedAt

        // Validate tên sản phẩm — bắt lỗi sớm thay vì để NullPointerException sau
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Tên sản phẩm không được để trống!");

        // Validate giá khởi điểm — giá âm hay 0 không có ý nghĩa kinh doanh
        if (startPrice <= 0)
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0!");

        this.name       = name;
        this.startPrice = startPrice;
        this.category   = ItemCategory.OTHER; // Danh mục mặc định — lớp con sẽ override
    }

    /**
     * In thông tin chi tiết sản phẩm ra console.
     * Mỗi lớp con (Electronics, Art, Vehicle) override để in đúng thông tin đặc thù.
     * <b>OOP — Polymorphism.</b>
     */
    @Override
    public abstract void printInfo();

    /**
     * Trả về chuỗi mô tả các thông tin đặc thù của từng loại sản phẩm.
     * Electronics: "Brand: X | Model: Y | Warranty: Z | Condition: W"
     * Art: "Artist: X | Year: Y | Medium: Z | Dimensions: W"
     * Vehicle: "Make: X | Model: Y | Year: Z | Mileage: W km | Fuel: V"
     * Được {@code ItemRepository} dùng để lưu vào cột {@code description} trong DB.
     */
    public abstract String getSpecificDetails();

    // ── Getters và Setters ──────────────────────────────────────────────────

    /** @return Tên sản phẩm. */
    public String getName() { return name; }

    /** Cập nhật tên sản phẩm (dùng khi Seller edit item). */
    public void setName(String name) { this.name = name; }

    /** @return Mô tả chi tiết — có thể null nếu chưa nhập. */
    public String getDescription() { return description; }

    /** Cập nhật mô tả và ghi nhận thời điểm thay đổi. */
    public void setDescription(String description) { this.description = description; markUpdated(); }

    /** @return Giá khởi điểm (VNĐ). */
    public double getStartPrice() { return startPrice; }

    /** Cập nhật giá khởi điểm (dùng khi Seller chỉnh sửa trước khi phiên bắt đầu). */
    public void setStartPrice(double price) { this.startPrice = price; }

    /** @return ID của Seller chủ sở hữu sản phẩm. */
    public String getSellerId() { return sellerId; }

    /** Gán Seller cho sản phẩm và ghi nhận thời điểm thay đổi. */
    public void setSellerId(String sellerId) { this.sellerId = sellerId; markUpdated(); }

    /** @return Danh mục sản phẩm. */
    public ItemCategory getCategory() { return category; }

    /** @return URL ảnh minh họa — có thể null. */
    public String getImageUrl() { return imageUrl; }

    /** Cập nhật URL ảnh sản phẩm. */
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; markUpdated(); }

    /** @return Chuỗi tóm tắt Item{id, name, startPrice}. */
    @Override
    public String toString() {
        return "Item{id='" + id + "', name='" + name + "', startPrice=" + startPrice + '}';
    }
}
