package com.bidvault.ITEM_HIERACHY; // Khai báo package chứa các lớp sản phẩm

import com.bidvault.abstract_base_cases.Entity; // Import lớp Entity để kế thừa id, createdAt, updatedAt

/**
 * Lớp trừu tượng Item - đại diện cho một sản phẩm được đưa ra đấu giá.
 *
 * <p>Kế thừa từ {@link Entity} và là lớp cha của các loại sản phẩm cụ thể:</p>
 * <pre>
 *   Entity → Item (abstract)
 *                 ├─ Electronics
 *                 ├─ Art
 *                 └─ Vehicle
 * </pre>
 *
 * <p>Lớp này áp dụng <b>Abstraction</b>: định nghĩa giao diện chung
 * ({@code printInfo}, {@code getSpecificDetails}) mà mọi loại sản phẩm
 * đều phải cài đặt theo cách riêng của mình.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidvault.ITEM_HIERACHY.Electronics
 * @see Art
 * @see Vehicle
 */
public abstract class Item extends Entity { // Item kế thừa Entity, abstract vì không thể có "sản phẩm chung chung"

    /** Tên sản phẩm, ví dụ: "iPhone 15 Pro", "Tranh sơn dầu hoa sen". */
    protected String name; // Tên sản phẩm

    /** Mô tả chi tiết về tình trạng, xuất xứ, đặc điểm của sản phẩm. */
    protected String description; // Mô tả sản phẩm

    /**
     * Giá khởi điểm của phiên đấu giá (đơn vị: VNĐ).
     * Người đặt giá đầu tiên phải đặt ít nhất bằng giá này.
     */
    protected double startPrice; // Giá khởi điểm, phải lớn hơn 0

    /** ID của {@link com.bidvault.USER_HIERACHY.Seller} sở hữu sản phẩm này. */
    protected String sellerId; // ID người bán

    /** Danh mục sản phẩm, xác định kiểu con tương ứng ({@link ItemCategory}). */
    protected ItemCategory category; // Danh mục: ELECTRONICS, ART, VEHICLE, OTHER

    /** Đường dẫn URL đến ảnh minh họa sản phẩm (có thể null nếu chưa upload). */
    protected String imageUrl; // URL ảnh sản phẩm, có thể null

    /**
     * Constructor chính: tạo Item với id, tên và giá khởi điểm.
     *
     * @param id         Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param name       Tên sản phẩm. Không được null hoặc rỗng.
     * @param startPrice Giá khởi điểm. Phải lớn hơn 0.
     * @throws IllegalArgumentException nếu name rỗng hoặc startPrice không hợp lệ.
     */
    public Item(String id, String name, double startPrice) { // Constructor chính
        super(id); // Gọi Entity để khởi tạo id, createdAt, updatedAt

        if (name == null || name.isBlank()) { // Kiểm tra tên sản phẩm không được rỗng
            throw new IllegalArgumentException("Tên sản phẩm không được để trống!"); // Ném lỗi nếu tên rỗng
        }
        if (startPrice <= 0) { // Kiểm tra giá khởi điểm phải dương
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0!"); // Ném lỗi nếu giá không hợp lệ
        }

        this.name = name;             // Gán tên sản phẩm
        this.startPrice = startPrice; // Gán giá khởi điểm
        this.category = ItemCategory.OTHER; // Danh mục mặc định, lớp con sẽ override
    }

    /**
     * In thông tin tổng quan của sản phẩm.
     * Mỗi lớp con phải override để in thêm thông tin đặc thù.
     */
    @Override
    public abstract void printInfo(); // Bắt buộc lớp con cài đặt (Polymorphism)

    /**
     * Trả về chuỗi mô tả các thuộc tính đặc thù của từng loại sản phẩm.
     *
     * <p>Ví dụ:</p>
     * <ul>
     *   <li>Electronics → {@code "Brand: Apple | Model: iPhone 15 | Warranty: 12 months"}</li>
     *   <li>Art → {@code "Artist: Van Gogh | Year: 1889 | Medium: Oil on canvas"}</li>
     * </ul>
     *
     * @return Chuỗi thông tin đặc thù của loại sản phẩm.
     */
    public abstract String getSpecificDetails(); // Bắt buộc lớp con cài đặt

    /** @return Tên sản phẩm. */
    public String getName() { // Getter cho tên sản phẩm
        return name; // Trả về tên
    }

    /** @return Mô tả sản phẩm, có thể null. */
    public String getDescription() { // Getter cho mô tả
        return description; // Trả về mô tả
    }

    /**
     * Cập nhật mô tả sản phẩm.
     * @param description Mô tả mới.
     */

    public void setName(String name) { this.name = name; }
    public void setStartPrice(double price) { this.startPrice = price; }

    public void setDescription(String description) { // Setter cho mô tả
        this.description = description; // Gán mô tả mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Giá khởi điểm của phiên đấu giá. */
    public double getStartPrice() { // Getter cho giá khởi điểm
        return startPrice; // Trả về giá khởi điểm
    }

    /** @return ID của người bán sở hữu sản phẩm. */
    public String getSellerId() { // Getter cho sellerId
        return sellerId; // Trả về ID người bán
    }

    /**
     * Gán người bán cho sản phẩm này.
     * @param sellerId ID của Seller.
     */
    public void setSellerId(String sellerId) { // Setter cho sellerId
        this.sellerId = sellerId; // Gán ID người bán
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Danh mục sản phẩm ({@link ItemCategory}). */
    public ItemCategory getCategory() { // Getter cho danh mục
        return category; // Trả về danh mục
    }

    /** @return URL ảnh sản phẩm, có thể null. */
    public String getImageUrl() { // Getter cho URL ảnh
        return imageUrl; // Trả về URL ảnh
    }

    /**
     * Cập nhật URL ảnh sản phẩm.
     * @param imageUrl Đường dẫn URL mới.
     */
    public void setImageUrl(String imageUrl) { // Setter cho URL ảnh
        this.imageUrl = imageUrl; // Gán URL ảnh mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /**
     * @return Chuỗi dạng {@code "Item{id='...', name='...', startPrice=...}"}
     */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Item{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", startPrice=" + startPrice +
                '}';
    }
}