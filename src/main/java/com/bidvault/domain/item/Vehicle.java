package com.bidvault.domain.item;

/**
 * Lớp Vehicle — phương tiện di chuyển trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Vehicle extends Item {

    private String make;
    private String model;
    private int year;
    private int mileage;
    private String fuelType;

    public Vehicle(String id, String name, double startPrice, String make) {
        super(id, name, startPrice);
        if (make == null || make.isBlank())
            throw new IllegalArgumentException("Hãng sản xuất không được để trống!");
        this.make     = make;
        this.category = ItemCategory.VEHICLE;
        this.year     = 0;
        this.mileage  = 0;
        this.fuelType = "Chưa xác định";
    }

    public Vehicle(String name, double startPrice, String make) {
        this(null, name, startPrice, make);
    }

    @Override
    public void printInfo() {
        System.out.println("====== PHƯƠNG TIỆN ======");
        System.out.println("ID            : " + id);
        System.out.println("Tên           : " + name);
        System.out.println("Hãng SX       : " + make);
        System.out.println("Model         : " + model);
        System.out.println("Năm SX        : " + (year == 0 ? "Chưa xác định" : year));
        System.out.println("Số km đã đi   : " + mileage + " km");
        System.out.println("Nhiên liệu    : " + fuelType);
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ");
        System.out.println("Mô tả         : " + description);
        System.out.println("=========================");
    }

    @Override
    public String getSpecificDetails() {
        return "Make: " + make + " | Model: " + model
                + " | Year: " + (year == 0 ? "Unknown" : year)
                + " | Mileage: " + mileage + " km | Fuel: " + fuelType;
    }

    public String getMake() { return make; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; markUpdated(); }
    public int getYear() { return year; }

    public void setYear(int year) {
        if (year <= 0) throw new IllegalArgumentException("Năm sản xuất không hợp lệ!");
        this.year = year;
        markUpdated();
    }

    public int getMileage() { return mileage; }

    public void setMileage(int mileage) {
        if (mileage < 0) throw new IllegalArgumentException("Số km không được âm!");
        this.mileage = mileage;
        markUpdated();
    }

    public String getFuelType() { return fuelType; }
    public void setFuelType(String fuelType) { this.fuelType = fuelType; markUpdated(); }

    @Override
    public String toString() {
        return "Vehicle{id='" + id + "', name='" + name + "', make='" + make + "'}";
    }
}
