package com.bidvault.domain.item;

/**
 * Lớp Electronics — sản phẩm điện tử trong hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance:</b> Kế thừa {@link Item}, ghi đè {@link #printInfo()}
 * và {@link #getSpecificDetails()} theo đúng hợp đồng abstract của lớp cha.</p>
 *
 * <p><b>Ví dụ sản phẩm:</b> MacBook Pro, Sony Alpha, iPhone 15 Pro, v.v.</p>
 *
 * <p><b>Lưu trữ DB:</b> Bảng {@code items}, category = "ELECTRONICS".
 * Thông tin mô tả lưu vào cột {@code description}.</p>
 */
public class Electronics extends Item {

    /**
     * Constructor đầy đủ — dùng khi tái tạo từ DB hoặc tạo với ID chỉ định.
     *
     * @param id         UUID từ DB hoặc tự sinh
     * @param name       Tên sản phẩm — không được rỗng
     * @param startPrice Giá khởi điểm — phải > 0
     */
    public Electronics(String id, String name, double startPrice) {
        super(id, name, startPrice);
        this.category = ItemCategory.ELECTRONICS;
    }

    /**
     * Constructor rút gọn — tạo mới không có ID (Entity tự sinh UUID).
     */
    public Electronics(String name, double startPrice) {
        this(null, name, startPrice);
    }

    /**
     * In thông tin đầy đủ của sản phẩm điện tử ra console.
     * Override từ Item.printInfo() — OOP Polymorphism.
     */
    @Override
    public void printInfo() {
        System.out.println("====== SẢN PHẨM ĐIỆN TỬ ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("===============================");
    }

    /**
     * Trả về chuỗi thông tin đặc thù của loại sản phẩm.
     * Dùng bởi các tầng khác khi cần nhận dạng loại item.
     */
    @Override
    public String getSpecificDetails() {
        return "Category: Electronics";
    }

    /** @return Chuỗi tóm tắt Electronics{id, name}. */
    @Override
    public String toString() {
        return "Electronics{id='" + id + "', name='" + name + "'}";
    }
}
