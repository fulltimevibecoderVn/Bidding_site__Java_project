package com.bidvault.ITEM_HIERACHY;

/**
 * Lớp Vehicle — phương tiện di chuyển trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính đặc thù:
 * hãng sản xuất, model, năm sản xuất, số km đã đi, loại nhiên liệu.</p>
 *
 * <p>Cây kế thừa: {@code Entity → Item → Vehicle}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Vehicle extends Item {

    /** Hãng sản xuất phương tiện, ví dụ: "Toyota", "Honda", "Mercedes-Benz". */
    private String make;

    /** Tên model cụ thể, ví dụ: "Camry", "Civic", "C300". */
    private String model;

    /**
     * Năm sản xuất (dương lịch), ví dụ: 2022.
     * 0 nếu chưa có thông tin. Càng mới → giá trị càng cao.
     */
    private int year;

    /**
     * Số km đã đi (odometer). 0 nếu xe mới hoặc chưa có thông tin.
     * Càng ít km → giá trị càng cao.
     */
    private int mileage;

    /** Loại nhiên liệu, ví dụ: "Xăng", "Dầu diesel", "Điện", "Hybrid". */
    private String fuelType;

    /**
     * Tạo Vehicle với các thông tin cơ bản.
     *
     * @param id         ID sản phẩm (null → tự sinh UUID)
     * @param name       Tên phương tiện, ví dụ: "Toyota Camry 2022"
     * @param startPrice Giá khởi điểm — phải > 0
     * @param make       Hãng sản xuất — không được null hoặc rỗng
     * @throws IllegalArgumentException nếu make null hoặc rỗng
     */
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

    /**
     * Tạo Vehicle không cần ID (tự sinh UUID).
     *
     * @param name       Tên phương tiện
     * @param startPrice Giá khởi điểm
     * @param make       Hãng sản xuất
     */
    public Vehicle(String name, double startPrice, String make) {
        this(null, name, startPrice, make);
    }

    /** In thông tin tổng quan và đặc thù của phương tiện ra console. */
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

    /**
     * @return Chuỗi thông tin đặc thù: make, model, year, mileage, fuelType.
     */
    @Override
    public String getSpecificDetails() {
        return "Make: " + make + " | Model: " + model
                + " | Year: " + (year == 0 ? "Unknown" : year)
                + " | Mileage: " + mileage + " km | Fuel: " + fuelType;
    }

    /** @return Hãng sản xuất phương tiện. */
    public String getMake() { return make; }

    /** @return Tên model phương tiện. */
    public String getModel() { return model; }

    /**
     * Cập nhật tên model.
     * @param model Tên model mới.
     */
    public void setModel(String model) { this.model = model; markUpdated(); }

    /** @return Năm sản xuất. 0 nếu chưa được cài đặt. */
    public int getYear() { return year; }

    /**
     * Cập nhật năm sản xuất.
     * @param year Năm sản xuất — phải > 0.
     * @throws IllegalArgumentException nếu <= 0.
     */
    public void setYear(int year) {
        if (year <= 0) throw new IllegalArgumentException("Năm sản xuất không hợp lệ!");
        this.year = year;
        markUpdated();
    }

    /** @return Số km đã đi. */
    public int getMileage() { return mileage; }

    /**
     * Cập nhật số km đã đi.
     * @param mileage Số km — phải >= 0.
     * @throws IllegalArgumentException nếu âm.
     */
    public void setMileage(int mileage) {
        if (mileage < 0) throw new IllegalArgumentException("Số km không được âm!");
        this.mileage = mileage;
        markUpdated();
    }

    /** @return Loại nhiên liệu của phương tiện. */
    public String getFuelType() { return fuelType; }

    /**
     * Cập nhật loại nhiên liệu.
     * @param fuelType Loại nhiên liệu mới, ví dụ: "Điện", "Hybrid".
     */
    public void setFuelType(String fuelType) { this.fuelType = fuelType; markUpdated(); }

    /** @return Chuỗi dạng {@code "Vehicle{id='...', name='...', make='...'}"}. */
    @Override
    public String toString() {
        return "Vehicle{id='" + id + "', name='" + name + "', make='" + make + "'}";
    }
}
