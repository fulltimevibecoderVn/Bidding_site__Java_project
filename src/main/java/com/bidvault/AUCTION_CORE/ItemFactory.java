package com.bidvault.AUCTION_CORE;

import com.bidvault.ITEM_HIERACHY.Art;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import com.bidvault.ITEM_HIERACHY.Vehicle;

import java.util.Map;

/**
 * Lớp ItemFactory — triển khai <b>Factory Method Pattern</b> để tạo các loại {@link Item}.
 *
 * <p>Thay vì code gọi trực tiếp {@code new Electronics(...)}, {@code new Art(...)},
 * v.v., tất cả đều đi qua {@link #createItem(ItemCategory, String, double, Map)}.
 * Điều này mang lại lợi ích:</p>
 * <ul>
 *   <li><b>Tách biệt khởi tạo:</b> Client không cần biết class con cụ thể nào được tạo</li>
 *   <li><b>Mở rộng dễ dàng:</b> Thêm loại Item mới chỉ cần thêm case trong factory</li>
 *   <li><b>Tập trung validation:</b> Kiểm tra tham số tại một nơi duy nhất</li>
 * </ul>
 *
 * <p>Lớp này chỉ có phương thức static, không cần khởi tạo đối tượng.</p>
 *
 * <p>Ví dụ sử dụng:</p>
 * <pre>
 *   Map&lt;String, Object&gt; params = new HashMap&lt;&gt;();
 *   params.put("brand", "Apple");
 *   params.put("warrantyMonths", 12);
 *   Item item = ItemFactory.createItem(ItemCategory.ELECTRONICS, "iPhone 15", 20000000.0, params);
 * </pre>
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

    /**
     * Constructor private — ngăn tạo đối tượng ItemFactory (đây là utility class thuần static).
     *
     * @throws UnsupportedOperationException luôn luôn, nếu ai cố gọi constructor này
     */
    private ItemFactory() {
        throw new UnsupportedOperationException("ItemFactory là utility class, không thể khởi tạo.");
    }

    /**
     * Factory Method chính: tạo một {@link Item} dựa trên loại danh mục.
     *
     * <p>Phân phối công việc đến factory method chuyên biệt dựa trên {@code category}.
     * Tham số đặc thù của từng loại được truyền qua {@code params}.</p>
     *
     * <p>Các key hỗ trợ trong {@code params}:</p>
     * <ul>
     *   <li><b>ELECTRONICS:</b> {@code "brand"} (String, bắt buộc), {@code "model"} (String), {@code "warrantyMonths"} (Integer)</li>
     *   <li><b>ART:</b> {@code "artist"} (String, bắt buộc), {@code "year"} (Integer), {@code "medium"} (String)</li>
     *   <li><b>VEHICLE:</b> {@code "make"} (String, bắt buộc), {@code "model"} (String), {@code "year"} (Integer), {@code "mileage"} (Integer)</li>
     * </ul>
     *
     * @param category   Loại sản phẩm cần tạo, không được null
     * @param name       Tên sản phẩm, không được null hoặc rỗng
     * @param startPrice Giá khởi điểm, phải > 0
     * @param params     Map tham số bổ sung đặc thù cho từng loại, có thể null (sẽ dùng giá trị mặc định)
     * @return Đối tượng {@link Item} đúng loại
     * @throws IllegalArgumentException nếu {@code category} null, {@code name} rỗng, hoặc {@code startPrice} <= 0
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

    /**
     * Tạo đối tượng {@link Electronics} với tham số từ map.
     *
     * @param name       Tên sản phẩm điện tử
     * @param startPrice Giá khởi điểm
     * @param params     Map tham số: {@code "brand"} bắt buộc
     * @return Đối tượng {@link Electronics} đã khởi tạo
     */
    private static Electronics createElectronics(String name, double startPrice, Map<String, Object> params) {
        Electronics item = new Electronics(name, startPrice, getStringParam(params, "brand", "Unknown Brand"));
        if (params != null && params.containsKey("model"))          item.setModel((String) params.get("model"));
        if (params != null && params.containsKey("warrantyMonths")) item.setWarrantyMonths((Integer) params.get("warrantyMonths"));
        if (params != null && params.containsKey("condition"))      item.setCondition((String) params.get("condition"));
        return item;
    }

    /**
     * Tạo đối tượng {@link Art} với tham số từ map.
     *
     * @param name       Tên tác phẩm nghệ thuật
     * @param startPrice Giá khởi điểm
     * @param params     Map tham số: {@code "artist"} bắt buộc
     * @return Đối tượng {@link Art} đã khởi tạo
     */
    private static Art createArt(String name, double startPrice, Map<String, Object> params) {
        Art item = new Art(name, startPrice, getStringParam(params, "artist", "Unknown Artist"));
        if (params != null && params.containsKey("year"))       item.setYear((Integer) params.get("year"));
        if (params != null && params.containsKey("medium"))     item.setMedium((String) params.get("medium"));
        if (params != null && params.containsKey("dimensions")) item.setDimensions((String) params.get("dimensions"));
        return item;
    }

    /**
     * Tạo đối tượng {@link Vehicle} với tham số từ map.
     *
     * @param name       Tên phương tiện
     * @param startPrice Giá khởi điểm
     * @param params     Map tham số: {@code "make"} bắt buộc
     * @return Đối tượng {@link Vehicle} đã khởi tạo
     */
    private static Vehicle createVehicle(String name, double startPrice, Map<String, Object> params) {
        Vehicle item = new Vehicle(name, startPrice, getStringParam(params, "make", "Unknown Make"));
        if (params != null && params.containsKey("model"))    item.setModel((String) params.get("model"));
        if (params != null && params.containsKey("year"))     item.setYear((Integer) params.get("year"));
        if (params != null && params.containsKey("mileage"))  item.setMileage((Integer) params.get("mileage"));
        if (params != null && params.containsKey("fuelType")) item.setFuelType((String) params.get("fuelType"));
        return item;
    }

    /**
     * Phương thức tiện ích: lấy giá trị String từ params map.
     *
     * <p>Trả về {@code defaultValue} nếu {@code params} null, key không tồn tại,
     * hoặc giá trị không phải String.</p>
     *
     * @param params       Map tham số, có thể null
     * @param key          Tên key cần lấy
     * @param defaultValue Giá trị mặc định nếu không tìm thấy
     * @return Giá trị String của key, hoặc defaultValue
     */
    private static String getStringParam(Map<String, Object> params, String key, String defaultValue) {
        if (params == null || !params.containsKey(key)) return defaultValue;
        Object value = params.get(key);
        return (value instanceof String s) ? s : defaultValue;
    }
}
