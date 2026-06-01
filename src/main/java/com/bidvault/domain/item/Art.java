package com.bidvault.domain.item;

/**
 * Lớp Art — tác phẩm nghệ thuật trong hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance:</b> Kế thừa {@link Item}, ghi đè {@link #printInfo()}
 * và {@link #getSpecificDetails()} theo đúng hợp đồng abstract của lớp cha.</p>
 *
 * <p><b>Ví dụ sản phẩm:</b> Tranh Bình Minh, tượng đồng, ảnh nghệ thuật, v.v.</p>
 *
 * <p><b>Lưu trữ DB:</b> Bảng {@code items}, category = "ART".
 * Thông tin mô tả lưu vào cột {@code description}.</p>
 */
public class Art extends Item {

    /**
     * Constructor đầy đủ — dùng khi tái tạo từ DB hoặc tạo với ID chỉ định.
     *
     * @param id         UUID từ DB hoặc tự sinh
     * @param name       Tên tác phẩm — không được rỗng
     * @param startPrice Giá khởi điểm — phải > 0
     */
    public Art(String id, String name, double startPrice) {
        super(id, name, startPrice);
        this.category = ItemCategory.ART;
    }

    /**
     * Constructor rút gọn — tạo mới không có ID (Entity tự sinh UUID).
     */
    public Art(String name, double startPrice) {
        this(null, name, startPrice);
    }

    /**
     * In thông tin đầy đủ của tác phẩm nghệ thuật ra console.
     * Override từ Item.printInfo() — OOP Polymorphism.
     */
    @Override
    public void printInfo() {
        System.out.println("====== TÁC PHẨM NGHỆ THUẬT ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("==================================");
    }

    /**
     * Trả về chuỗi thông tin đặc thù của loại sản phẩm.
     * Dùng bởi các tầng khác khi cần nhận dạng loại item.
     */
    @Override
    public String getSpecificDetails() {
        return "Category: Art";
    }

    /** @return Chuỗi tóm tắt Art{id, name}. */
    @Override
    public String toString() {
        return "Art{id='" + id + "', name='" + name + "'}";
    }
}
