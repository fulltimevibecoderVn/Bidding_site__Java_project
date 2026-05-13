package com.bidvault.ITEM_HIERACHY; // Khai báo package chứa các lớp sản phẩm

import com.bidvault.abstract_base_cases.Entity;

/**
 * Lớp Vehicle - đại diện cho phương tiện di chuyển trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính đặc thù:
 * hãng sản xuất, model, năm sản xuất, số km đã đi, loại nhiên liệu.</p>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → Item → Vehicle
 * </pre>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Vehicle extends Item { // Vehicle kế thừa Item, đại diện phương tiện di chuyển

    /** Hãng sản xuất phương tiện, ví dụ: "Toyota", "Honda", "Mercedes-Benz". */
    private String make; // Hãng sản xuất

    /** Tên model cụ thể, ví dụ: "Camry", "Civic", "C300". */
    private String model; // Model phương tiện

    /**
     * Năm sản xuất (dương lịch), ví dụ: 2020.
     * Ảnh hưởng lớn đến giá trị đấu giá.
     */
    private int year; // Năm sản xuất

    /**
     * Số km đã đi (odometer).
     * 0 nghĩa là xe mới hoặc chưa có thông tin.
     * Càng ít km → giá trị càng cao.
     */
    private int mileage; // Số km đã đi

    /**
     * Loại nhiên liệu, ví dụ: "Xăng", "Dầu diesel", "Điện", "Hybrid".
     * Ảnh hưởng đến chi phí vận hành và môi trường.
     */
    private String fuelType; // Loại nhiên liệu

    /**
     * Constructor đầy đủ: tạo Vehicle với các thông tin cơ bản.
     *
     * @param id         Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param name       Tên phương tiện, ví dụ: "Toyota Camry 2022".
     * @param startPrice Giá khởi điểm. Phải lớn hơn 0.
     * @param make       Hãng sản xuất. Không được null hoặc rỗng.
     */
    public Vehicle(String id, String name, double startPrice, String make) { // Constructor chính
        super(id, name, startPrice); // Gọi constructor Item để khởi tạo id, name, startPrice

        if (make == null || make.isBlank()) { // Kiểm tra hãng sản xuất không được rỗng
            throw new IllegalArgumentException("Hãng sản xuất không được để trống!"); // Ném lỗi nếu rỗng
        }

        this.make = make;                     // Gán hãng sản xuất
        this.category = ItemCategory.VEHICLE; // Gán đúng danh mục cho Vehicle
        this.year = 0;                        // Mặc định 0: chưa có thông tin năm
        this.mileage = 0;                     // Mặc định 0: chưa có thông tin km
        this.fuelType = "Chưa xác định";      // Mặc định: chưa có thông tin nhiên liệu
    }

    /**
     * Constructor rút gọn: tự sinh UUID.
     *
     * @param name       Tên phương tiện.
     * @param startPrice Giá khởi điểm.
     * @param make       Hãng sản xuất.
     */
    public Vehicle(String name, double startPrice, String make) { // Constructor không cần id
        this(null, name, startPrice, make); // Gọi constructor đầy đủ với id=null
    }

    /**
     * In thông tin tổng quan và đặc thù của phương tiện.
     * Override {@code printInfo()} từ {@link Item}/{@link com.bidvault.abstract_base_cases/Entity}.
     */
    @Override
    public void printInfo() { // Cài đặt printInfo() cho Vehicle
        System.out.println("====== PHƯƠNG TIỆN ======");          // In tiêu đề
        System.out.println("ID            : " + id);              // In ID từ Entity
        System.out.println("Tên           : " + name);            // In tên từ Item
        System.out.println("Hãng SX       : " + make);            // In hãng sản xuất
        System.out.println("Model         : " + model);           // In model
        System.out.println("Năm SX        : " + (year == 0 ? "Chưa xác định" : year)); // In năm (kiểm tra 0)
        System.out.println("Số km đã đi   : " + mileage + " km"); // In số km
        System.out.println("Nhiên liệu    : " + fuelType);        // In loại nhiên liệu
        System.out.println("Giá khởi điểm : " + startPrice + " VNĐ"); // In giá từ Item
        System.out.println("Mô tả         : " + description);     // In mô tả từ Item
        System.out.println("=========================");           // Kết thúc
    }

    /**
     * Trả về chuỗi thông tin đặc thù của phương tiện.
     * Override {@code getSpecificDetails()} từ {@link Item}.
     *
     * @return Chuỗi mô tả make, model, year, mileage, fuelType.
     */
    @Override
    public String getSpecificDetails() { // Cài đặt getSpecificDetails() cho Vehicle
        return "Make: " + make +                                   // Thêm hãng sản xuất
                " | Model: " + model +                             // Thêm model
                " | Year: " + (year == 0 ? "Unknown" : year) +    // Thêm năm (kiểm tra 0)
                " | Mileage: " + mileage + " km" +                 // Thêm số km
                " | Fuel: " + fuelType;                            // Thêm loại nhiên liệu
    }

    /** @return Hãng sản xuất phương tiện. */
    public String getMake() { // Getter cho hãng sản xuất
        return make; // Trả về hãng sản xuất
    }

    /** @return Tên model phương tiện, có thể null nếu chưa được cài đặt. */
    public String getModel() { // Getter cho model
        return model; // Trả về model
    }

    /**
     * Cập nhật tên model.
     * @param model Tên model mới.
     */
    public void setModel(String model) { // Setter cho model
        this.model = model; // Gán model mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Năm sản xuất. 0 nếu chưa được cài đặt. */
    public int getYear() { // Getter cho năm sản xuất
        return year; // Trả về năm sản xuất
    }

    /**
     * Cập nhật năm sản xuất.
     * @param year Năm sản xuất. Phải > 0.
     */
    public void setYear(int year) { // Setter cho năm sản xuất
        if (year <= 0) { // Năm phải dương
            throw new IllegalArgumentException("Năm sản xuất không hợp lệ!"); // Ném lỗi nếu không hợp lệ
        }
        this.year = year; // Gán năm sản xuất
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Số km đã đi. */
    public int getMileage() { // Getter cho số km
        return mileage; // Trả về số km
    }

    /**
     * Cập nhật số km đã đi.
     * @param mileage Số km. Phải >= 0.
     */
    public void setMileage(int mileage) { // Setter cho số km
        if (mileage < 0) { // Số km không được âm
            throw new IllegalArgumentException("Số km không được âm!"); // Ném lỗi nếu âm
        }
        this.mileage = mileage; // Gán số km
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Loại nhiên liệu của phương tiện. */
    public String getFuelType() { // Getter cho loại nhiên liệu
        return fuelType; // Trả về loại nhiên liệu
    }

    /**
     * Cập nhật loại nhiên liệu.
     * @param fuelType Loại nhiên liệu mới, ví dụ: "Xăng", "Điện".
     */
    public void setFuelType(String fuelType) { // Setter cho loại nhiên liệu
        this.fuelType = fuelType; // Gán loại nhiên liệu mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Chuỗi dạng {@code "Vehicle{id='...', name='...', make='...'}"}. */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Vehicle{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", make='" + make + '\'' +
                '}';
    }
}