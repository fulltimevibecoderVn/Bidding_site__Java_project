package com.bidvault.ITEM_HIERACHY;

import java.util.HashMap;
import java.util.UUID;

/**
 * Lớp Electronics — sản phẩm điện tử trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính đặc thù:
 * thương hiệu, model, số tháng bảo hành, tình trạng máy.</p>
 *
 * <p>Cây kế thừa: {@code Entity → Item → Electronics}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Electronics extends Item {

    /** Thương hiệu sản phẩm, ví dụ: "Apple", "Samsung", "Sony". */
    private String brand;

    /** Tên model cụ thể, ví dụ: "MacBook M3 Pro", "Galaxy S24 Ultra". */
    private String model;

    /** Số tháng bảo hành còn lại. 0 nếu hết bảo hành hoặc chưa có thông tin. */
    private int warrantyMonths;

    /** Tình trạng sản phẩm, ví dụ: "Mới 100%", "Đã qua sử dụng", "Còn bảo hành". */
    private String condition;

    /**
     * Tạo Electronics với id, tên, giá và thương hiệu.
     *
     * @param id         ID sản phẩm (null → tự sinh UUID)
     * @param name       Tên sản phẩm — không được null/rỗng
     * @param startPrice Giá khởi điểm — phải > 0
     * @param brand      Thương hiệu — không được null/rỗng
     * @throws IllegalArgumentException nếu brand null hoặc rỗng
     */
    public Electronics(String id, String name, double startPrice, String brand) {
        super(id, name, startPrice);
        if (brand == null || brand.isBlank())
            throw new IllegalArgumentException("Thương hiệu không được để trống!");
        this.brand          = brand;
        this.category       = ItemCategory.ELECTRONICS;
        this.warrantyMonths = 0;
        this.condition      = "Chưa xác định";
    }

    /**
     * Tạo Electronics không cần ID (tự sinh UUID).
     *
     * @param name       Tên sản phẩm
     * @param startPrice Giá khởi điểm
     * @param brand      Thương hiệu
     */
    public Electronics(String name, double startPrice, String brand) {
        this(UUID.randomUUID().toString(), name, startPrice, brand);
    }

    /**
     * Tạo Electronics từ params dạng map — thường dùng khi nhận dữ liệu từ form UI.
     *
     * @param name       Tên sản phẩm
     * @param startPrice Giá khởi điểm
     * @param params     Map chứa: {@code brand}, {@code model}, {@code condition}, {@code warranty}
     */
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

    /** In thông tin sản phẩm điện tử ra console. */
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
     * @return Chuỗi thông tin đặc thù: brand, model, warranty, condition.
     */
    @Override
    public String getSpecificDetails() {
        return "Brand: " + brand + " | Model: " + model
                + " | Warranty: " + warrantyMonths + " | Condition: " + condition;
    }

    /** @return Thương hiệu sản phẩm. */
    public String getBrand() { return brand; }

    /** @return Tên model sản phẩm. */
    public String getModel() { return model; }

    /**
     * Cập nhật model sản phẩm.
     * @param model Tên model mới.
     */
    public void setModel(String model) { this.model = model; markUpdated(); }

    /** @return Số tháng bảo hành còn lại. */
    public int getWarrantyMonths() { return warrantyMonths; }

    /**
     * Cập nhật số tháng bảo hành.
     * @param warrantyMonths Số tháng — phải >= 0.
     * @throws IllegalArgumentException nếu âm.
     */
    public void setWarrantyMonths(int warrantyMonths) {
        if (warrantyMonths < 0) throw new IllegalArgumentException("Số tháng bảo hành không được âm!");
        this.warrantyMonths = warrantyMonths;
        markUpdated();
    }

    /** @return Tình trạng sản phẩm. */
    public String getCondition() { return condition; }

    /**
     * Cập nhật tình trạng sản phẩm.
     * @param condition Tình trạng mới.
     */
    public void setCondition(String condition) { this.condition = condition; markUpdated(); }

    /** @return Chuỗi dạng {@code "Electronics{id='...', name='...', brand='...'}"}. */
    @Override
    public String toString() {
        return "Electronics{id='" + id + "', name='" + name + "', brand='" + brand + "'}";
    }
}
