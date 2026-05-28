package com.bidvault.domain.item;

import java.util.HashMap;
import java.util.UUID;

/**
 * Lớp Electronics — sản phẩm điện tử trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Electronics extends Item {

    /** Thương hiệu sản phẩm. */
    private String brand;

    /** Tên model cụ thể. */
    private String model;

    /** Số tháng bảo hành còn lại. */
    private int warrantyMonths;

    /** Tình trạng sản phẩm. */
    private String condition;

    public Electronics(String id, String name, double startPrice, String brand) {
        super(id, name, startPrice);
        if (brand == null || brand.isBlank())
            throw new IllegalArgumentException("Thương hiệu không được để trống!");
        this.brand          = brand;
        this.category       = ItemCategory.ELECTRONICS;
        this.warrantyMonths = 0;
        this.condition      = "Chưa xác định";
    }

    public Electronics(String name, double startPrice, String brand) {
        this(UUID.randomUUID().toString(), name, startPrice, brand);
    }

    public Electronics(String name, int startPrice, HashMap<String, String> params) {
        super(UUID.randomUUID().toString(), name, startPrice);
        this.brand     = params.getOrDefault("brand", "Unknown");
        this.model     = params.getOrDefault("model", "Unknown");
        this.condition = params.getOrDefault("condition", "Unknown");
        try {
            this.warrantyMonths = Integer.parseInt(params.getOrDefault("warranty", "0"));
        } catch (NumberFormatException e) {
            this.warrantyMonths = 0;
        }
        this.category = ItemCategory.ELECTRONICS;
    }

    @Override
    public void printInfo() {
        System.out.println("====== SẢN PHẨM ĐIỆN TỬ ======");
        System.out.println("ID           : " + id);
        System.out.println("Tên          : " + name);
        System.out.println("Thương hiệu  : " + brand);
        System.out.println("Model        : " + model);
        System.out.println("Tình trạng   : " + condition);
        System.out.println("Bảo hành     : " + warrantyMonths + " tháng");
        System.out.println("Giá khởi điểm: " + startPrice + " VNĐ");
        System.out.println("===============================");
    }

    @Override
    public String getSpecificDetails() {
        return "Brand: " + brand + " | Model: " + model
                + " | Warranty: " + warrantyMonths + " | Condition: " + condition;
    }

    public String getBrand() { return brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; markUpdated(); }
    public int getWarrantyMonths() { return warrantyMonths; }

    public void setWarrantyMonths(int warrantyMonths) {
        if (warrantyMonths < 0) throw new IllegalArgumentException("Số tháng bảo hành không được âm!");
        this.warrantyMonths = warrantyMonths;
        markUpdated();
    }

    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition; markUpdated(); }

    @Override
    public String toString() {
        return "Electronics{id='" + id + "', name='" + name + "', brand='" + brand + "'}";
    }
}
