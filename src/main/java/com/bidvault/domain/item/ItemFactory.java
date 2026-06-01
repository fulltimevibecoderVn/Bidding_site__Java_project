package com.bidvault.domain.item;

import java.util.Map;

/**
 * Lớp ItemFactory — triển khai <b>Factory Method Pattern</b> để tạo các loại {@link Item}.
 *
 * <p><b>Factory Pattern là gì?</b>
 * Thay vì caller tự {@code new Electronics(...)} hay {@code new Art(...)},
 * caller chỉ cần gọi {@code ItemFactory.createItem(category, name, price, params)}.
 * Factory quyết định tạo lớp con nào tùy theo {@code category}.</p>
 *
 * <p><b>Lợi ích:</b>
 * <ul>
 *   <li>Tách logic tạo object khỏi nơi sử dụng</li>
 *   <li>Thêm loại item mới chỉ cần thêm case vào switch — không sửa code caller</li>
 * </ul>
 * </p>
 *
 * @see Item
 * @see Electronics
 * @see Art
 * @see Vehicle
 * @see ItemCategory
 */
public class ItemFactory {

    /**
     * Constructor private — đây là utility class, không cho phép tạo instance.
     */
    private ItemFactory() {
        throw new UnsupportedOperationException("ItemFactory là utility class, không thể khởi tạo.");
    }

    /**
     * Factory Method chính: tạo một {@link Item} dựa trên loại danh mục.
     *
     * @param category   Loại sản phẩm cần tạo — không được null
     * @param name       Tên sản phẩm — không được null/rỗng
     * @param startPrice Giá khởi điểm — phải > 0
     * @param params     Tham số bổ sung (không dùng hiện tại, giữ lại để mở rộng sau)
     * @return Đối tượng {@link Item} đúng loại (Electronics / Art / Vehicle)
     * @throws IllegalArgumentException nếu category null, name rỗng, startPrice <= 0,
     *                                  hoặc category là OTHER
     */
    public static Item createItem(ItemCategory category, String name,
                                  double startPrice, Map<String, Object> params) {
        if (category == null)
            throw new IllegalArgumentException("Loại sản phẩm (category) không được null.");
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Tên sản phẩm không được null hoặc rỗng.");
        if (startPrice <= 0)
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0, nhận được: " + startPrice);

        // Switch expression (Java 14+) — phân nhánh tạo item theo loại
        return switch (category) {
            case ELECTRONICS -> new Electronics(name, startPrice);
            case ART         -> new Art(name, startPrice);
            case VEHICLE     -> new Vehicle(name, startPrice);
            // OTHER không có constructor cụ thể — throw nếu gặp
            default          -> throw new IllegalArgumentException("Loại sản phẩm không được hỗ trợ: " + category);
        };
    }
}
