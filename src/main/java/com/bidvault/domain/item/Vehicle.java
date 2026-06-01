package com.bidvault.domain.item;

public class Vehicle extends Item {

    public Vehicle(String id, String name, double startPrice) {
        super(id, name, startPrice);
        this.category = ItemCategory.VEHICLE;
    }

    public Vehicle(String name, double startPrice) {
        this(null, name, startPrice);
    }

    @Override
    public void printInfo() {
        System.out.println("====== PHƯƠNG TIỆN ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("=========================");
    }

    @Override
    public String getSpecificDetails() {
        return "Category: Vehicle";
    }

    @Override
    public String toString() {
        return "Vehicle{id='" + id + "', name='" + name + "'}";
    }
}
