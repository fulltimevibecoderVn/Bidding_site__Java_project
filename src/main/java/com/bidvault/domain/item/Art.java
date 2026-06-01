package com.bidvault.domain.item;

public class Art extends Item {

    public Art(String id, String name, double startPrice) {
        super(id, name, startPrice);
        this.category = ItemCategory.ART;
    }

    public Art(String name, double startPrice) {
        this(null, name, startPrice);
    }

    @Override
    public void printInfo() {
        System.out.println("====== TÁC PHẨM NGHỆ THUẬT ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("==================================");
    }

    @Override
    public String getSpecificDetails() {
        return "Category: Art";
    }

    @Override
    public String toString() {
        return "Art{id='" + id + "', name='" + name + "'}";
    }
}
