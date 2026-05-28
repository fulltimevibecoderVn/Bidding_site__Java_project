package com.bidvault.domain.item;

import java.util.Map;

/**
 * Lớp ItemFactory — triển khai <b>Factory Method Pattern</b> để tạo các loại {@link Item}.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Item
 * @see Electronics
 * @see Art
 * @see Vehicle
 * @see ItemCategory
 */
public class ItemFactory {

    private ItemFactory() {
        throw new UnsupportedOperationException("ItemFactory là utility class, không thể khởi tạo.");
    }

    /**
     * Factory Method chính: tạo một {@link Item} dựa trên loại danh mục.
     *
     * @param category   Loại sản phẩm cần tạo, không được null
     * @param name       Tên sản phẩm, không được null hoặc rỗng
     * @param startPrice Giá khởi điểm, phải > 0
     * @param params     Map tham số bổ sung đặc thù cho từng loại, có thể null
     * @return Đối tượng {@link Item} đúng loại
     */
    public static Item createItem(ItemCategory category, String name,
                                  double startPrice, Map<String, Object> params) {
        if (category == null)
            throw new IllegalArgumentException("Loại sản phẩm (category) không được null.");
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Tên sản phẩm không được null hoặc rỗng.");
        if (startPrice <= 0)
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0, nhận được: " + startPrice);

        return switch (category) {
            case ELECTRONICS -> createElectronics(name, startPrice, params);
            case ART         -> createArt(name, startPrice, params);
            case VEHICLE     -> createVehicle(name, startPrice, params);
            default          -> throw new IllegalArgumentException("Loại sản phẩm không được hỗ trợ: " + category);
        };
    }

    private static Electronics createElectronics(String name, double startPrice, Map<String, Object> params) {
        Electronics item = new Electronics(name, startPrice, getStringParam(params, "brand", "Unknown Brand"));
        if (params != null && params.containsKey("model"))          item.setModel((String) params.get("model"));
        if (params != null && params.containsKey("warrantyMonths")) item.setWarrantyMonths((Integer) params.get("warrantyMonths"));
        if (params != null && params.containsKey("condition"))      item.setCondition((String) params.get("condition"));
        return item;
    }

    private static Art createArt(String name, double startPrice, Map<String, Object> params) {
        Art item = new Art(name, startPrice, getStringParam(params, "artist", "Unknown Artist"));
        if (params != null && params.containsKey("year"))       item.setYear((Integer) params.get("year"));
        if (params != null && params.containsKey("medium"))     item.setMedium((String) params.get("medium"));
        if (params != null && params.containsKey("dimensions")) item.setDimensions((String) params.get("dimensions"));
        return item;
    }

    private static Vehicle createVehicle(String name, double startPrice, Map<String, Object> params) {
        Vehicle item = new Vehicle(name, startPrice, getStringParam(params, "make", "Unknown Make"));
        if (params != null && params.containsKey("model"))    item.setModel((String) params.get("model"));
        if (params != null && params.containsKey("year"))     item.setYear((Integer) params.get("year"));
        if (params != null && params.containsKey("mileage"))  item.setMileage((Integer) params.get("mileage"));
        if (params != null && params.containsKey("fuelType")) item.setFuelType((String) params.get("fuelType"));
        return item;
    }

    private static String getStringParam(Map<String, Object> params, String key, String defaultValue) {
        if (params == null || !params.containsKey(key)) return defaultValue;
        Object value = params.get(key);
        return (value instanceof String s) ? s : defaultValue;
    }
}
