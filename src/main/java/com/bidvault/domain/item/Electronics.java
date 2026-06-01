package com.bidvault.domain.item;

public class Electronics extends Item {

    public Electronics(String id, String name, double startPrice) {
        super(id, name, startPrice);
        this.category = ItemCategory.ELECTRONICS;
    }

    public Electronics(String name, double startPrice) {
        this(null, name, startPrice);
    }

    @Override
    public void printInfo() {
        System.out.println("====== SẢN PHẨM ĐIỆN TỬ ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("===============================");
    }

    @Override
    public String getSpecificDetails() {
        return "Category: Electronics";
    }

    @Override
    public String toString() {
        return "Electronics{id='" + id + "', name='" + name + "'}";
    }
}
