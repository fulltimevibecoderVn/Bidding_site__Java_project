package com.bidvault.ITEM_HIERACHY;

import java.util.HashMap;
import java.util.UUID;

/**
 * Lớp Electronics đại diện cho sản phẩm điện tử trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính riêng:
 * brand, model, warranty, condition.</p>
 */
public class Electronics extends Item {

    /** Thương hiệu sản phẩm (Apple, Samsung...) */
    private String brand;

    /** Model sản phẩm (MacBook M1, iPhone 15...) */
    private String model;

    /** Số tháng bảo hành còn lại */
    private int warrantyMonths;

    /** Tình trạng sản phẩm */
    private String condition;

    /**
     * Constructor đầy đủ.
     *
     * @param id ID sản phẩm (có thể null → sẽ tự sinh)
     * @param name tên sản phẩm
     * @param startPrice giá khởi điểm
     * @param brand thương hiệu
     */
    public Electronics(String id, String name, double startPrice, String brand) {
        super(id, name, startPrice); // gọi constructor của Item

        if (brand == null || brand.isBlank()) {
            throw new IllegalArgumentException("Thương hiệu không được để trống!");
        }

        this.brand = brand;
        this.category = ItemCategory.ELECTRONICS;
        this.warrantyMonths = 0;
        this.condition = "Chưa xác định";
    }

    /**
     * Constructor rút gọn (tự sinh ID).
     */
    public Electronics(String name, double startPrice, String brand) {
        this(UUID.randomUUID().toString(), name, startPrice, brand);
    }

    /**
     * Constructor dùng cho UI (truyền params dạng map).
     *
     * @param name tên sản phẩm
     * @param startPrice giá khởi điểm
     * @param params map chứa thông tin bổ sung:
     *               brand, model, condition, warranty
     */
    public Electronics(String name, int startPrice, HashMap<String, String> params) {

        // Tạo ID tự động
        super(UUID.randomUUID().toString(), name, startPrice);

        // Lấy dữ liệu từ params (nếu không có → default)
        this.brand = params.getOrDefault("brand", "Unknown");
        this.model = params.getOrDefault("model", "Unknown");
        this.condition = params.getOrDefault("condition", "Unknown");

        // Parse warranty từ String → int
        try {
            this.warrantyMonths = Integer.parseInt(
                    params.getOrDefault("warranty", "0")
            );
        } catch (Exception e) {
            this.warrantyMonths = 0; // fallback nếu lỗi
        }

        this.category = ItemCategory.ELECTRONICS;
    }

    /**
     * In thông tin sản phẩm ra console.
     */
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

    /**
     * Trả về chuỗi mô tả chi tiết riêng của Electronics.
     */
    @Override
    public String getSpecificDetails() {
        return "Brand: " + brand +
                " | Model: " + model +
                " | Warranty: " + warrantyMonths +
                " | Condition: " + condition;
    }

    /** Getter brand */
    public String getBrand() { return brand; }

    /** Getter model */
    public String getModel() { return model; }

    /** Setter model */
    public void setModel(String model) {
        this.model = model;
        markUpdated(); // đánh dấu object đã thay đổi
    }

    /** Getter warranty */
    public int getWarrantyMonths() { return warrantyMonths; }

    /** Setter warranty */
    public void setWarrantyMonths(int warrantyMonths) {
        if (warrantyMonths < 0) {
            throw new IllegalArgumentException("Không được âm!");
        }
        this.warrantyMonths = warrantyMonths;
        markUpdated();
    }

    /** Getter condition */
    public String getCondition() { return condition; }

    /** Setter condition */
    public void setCondition(String condition) {
        this.condition = condition;
        markUpdated();
    }

    /**
     * Override toString để debug dễ hơn
     */
    @Override
    public String toString() {
        return "Electronics{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", brand='" + brand + '\'' +
                '}';
    }
}