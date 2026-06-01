package com.bidvault.domain.item;

import java.util.Map;

public class ItemFactory {

    private ItemFactory() {
        throw new UnsupportedOperationException("ItemFactory là utility class, không thể khởi tạo.");
    }

    public static Item createItem(ItemCategory category, String name,
                                  double startPrice, Map<String, Object> params) {
        if (category == null)
            throw new IllegalArgumentException("Loại sản phẩm (category) không được null.");
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Tên sản phẩm không được null hoặc rỗng.");
        if (startPrice <= 0)
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0, nhận được: " + startPrice);

        return switch (category) {
            case ELECTRONICS -> new Electronics(name, startPrice);
            case ART         -> new Art(name, startPrice);
            case VEHICLE     -> new Vehicle(name, startPrice);

            default          -> throw new IllegalArgumentException("Loại sản phẩm không được hỗ trợ: " + category);
        };
    }
}
