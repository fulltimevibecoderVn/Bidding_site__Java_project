package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import com.bidvault.ITEM_HIERACHY.Art;          // Import lớp sản phẩm Art
import com.bidvault.ITEM_HIERACHY.Electronics;  // Import lớp sản phẩm Electronics
import com.bidvault.ITEM_HIERACHY.Item;          // Import lớp trừu tượng Item
import com.bidvault.ITEM_HIERACHY.ItemCategory;  // Import enum phân loại sản phẩm
import com.bidvault.ITEM_HIERACHY.Vehicle;       // Import lớp sản phẩm Vehicle

import java.util.Map; // Import Map để nhận tham số mở rộng

/**
 * Lớp ItemFactory - triển khai <b>Factory Method Pattern</b> để tạo các loại {@link Item}.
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
public class ItemFactory { // Factory class: chỉ có static methods, không cần khởi tạo

    /**
     * Constructor private: ngăn tạo đối tượng ItemFactory (đây là utility class thuần static).
     */
    private ItemFactory() { // Ngăn khởi tạo: ItemFactory là utility class, chỉ dùng static methods
        throw new UnsupportedOperationException("ItemFactory là utility class, không thể khởi tạo."); // Ném lỗi nếu ai cố gọi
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
    public static Item createItem(ItemCategory category, String name, // Factory method: tạo Item theo loại
                                  double startPrice, Map<String, Object> params) {
        if (category == null) { // Kiểm tra category không null
            throw new IllegalArgumentException("Loại sản phẩm (category) không được null."); // Lỗi đầu vào
        }
        if (name == null || name.isBlank()) { // Kiểm tra tên sản phẩm hợp lệ
            throw new IllegalArgumentException("Tên sản phẩm không được null hoặc rỗng."); // Lỗi đầu vào
        }
        if (startPrice <= 0) { // Kiểm tra giá khởi điểm hợp lệ
            throw new IllegalArgumentException("Giá khởi điểm phải lớn hơn 0, nhận được: " + startPrice); // Lỗi đầu vào
        }

        return switch (category) { // Phân phối tạo đối tượng theo từng loại danh mục
            case ELECTRONICS -> createElectronics(name, startPrice, params); // Tạo Electronics
            case ART         -> createArt(name, startPrice, params);         // Tạo Art
            case VEHICLE     -> createVehicle(name, startPrice, params);     // Tạo Vehicle
            default          -> throw new IllegalArgumentException("Loại sản phẩm không được hỗ trợ: " + category); // Loại chưa xử lý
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
    private static Electronics createElectronics(String name, double startPrice, Map<String, Object> params) { // Tạo sản phẩm điện tử
        String brand = getStringParam(params, "brand", "Unknown Brand"); // Lấy brand từ params, mặc định "Unknown Brand"
        Electronics item = new Electronics(name, startPrice, brand); // Tạo đối tượng Electronics

        if (params != null && params.containsKey("model")) { // Kiểm tra có truyền model không
            item.setModel((String) params.get("model")); // Gán model nếu có
        }
        if (params != null && params.containsKey("warrantyMonths")) { // Kiểm tra có truyền bảo hành không
            item.setWarrantyMonths((Integer) params.get("warrantyMonths")); // Gán thời gian bảo hành nếu có
        }
        if (params != null && params.containsKey("condition")) { // Kiểm tra có truyền tình trạng không
            item.setCondition((String) params.get("condition")); // Gán tình trạng máy nếu có
        }

        return item; // Trả về Electronics đã tạo
    }

    /**
     * Tạo đối tượng {@link Art} với tham số từ map.
     *
     * @param name       Tên tác phẩm nghệ thuật
     * @param startPrice Giá khởi điểm
     * @param params     Map tham số: {@code "artist"} bắt buộc
     * @return Đối tượng {@link Art} đã khởi tạo
     */
    private static Art createArt(String name, double startPrice, Map<String, Object> params) { // Tạo sản phẩm nghệ thuật
        String artist = getStringParam(params, "artist", "Unknown Artist"); // Lấy tên nghệ sĩ, mặc định "Unknown Artist"
        Art item = new Art(name, startPrice, artist); // Tạo đối tượng Art

        if (params != null && params.containsKey("year")) { // Kiểm tra có truyền năm sáng tác không
            item.setYear((Integer) params.get("year")); // Gán năm sáng tác nếu có
        }
        if (params != null && params.containsKey("medium")) { // Kiểm tra có truyền chất liệu không
            item.setMedium((String) params.get("medium")); // Gán chất liệu tác phẩm nếu có
        }
        if (params != null && params.containsKey("dimensions")) { // Kiểm tra có truyền kích thước không
            item.setDimensions((String) params.get("dimensions")); // Gán kích thước tác phẩm nếu có
        }

        return item; // Trả về Art đã tạo
    }

    /**
     * Tạo đối tượng {@link Vehicle} với tham số từ map.
     *
     * @param name       Tên phương tiện
     * @param startPrice Giá khởi điểm
     * @param params     Map tham số: {@code "make"} bắt buộc
     * @return Đối tượng {@link Vehicle} đã khởi tạo
     */
    private static Vehicle createVehicle(String name, double startPrice, Map<String, Object> params) { // Tạo sản phẩm phương tiện
        String make = getStringParam(params, "make", "Unknown Make"); // Lấy hãng xe, mặc định "Unknown Make"
        Vehicle item = new Vehicle(name, startPrice, make); // Tạo đối tượng Vehicle

        if (params != null && params.containsKey("model")) { // Kiểm tra có truyền model không
            item.setModel((String) params.get("model")); // Gán model xe nếu có
        }
        if (params != null && params.containsKey("year")) { // Kiểm tra có truyền năm sản xuất không
            item.setYear((Integer) params.get("year")); // Gán năm sản xuất nếu có
        }
        if (params != null && params.containsKey("mileage")) { // Kiểm tra có truyền số km không
            item.setMileage((Integer) params.get("mileage")); // Gán số km đã đi nếu có
        }
        if (params != null && params.containsKey("fuelType")) { // Kiểm tra có truyền loại nhiên liệu không
            item.setFuelType((String) params.get("fuelType")); // Gán loại nhiên liệu nếu có
        }

        return item; // Trả về Vehicle đã tạo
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
    private static String getStringParam(Map<String, Object> params, String key, String defaultValue) { // Lấy String từ map với giá trị mặc định
        if (params == null || !params.containsKey(key)) { // Kiểm tra map null hoặc không có key
            return defaultValue; // Trả về giá trị mặc định
        }
        Object value = params.get(key); // Lấy giá trị từ map
        return (value instanceof String s) ? s : defaultValue; // Trả về String nếu đúng kiểu, ngược lại dùng mặc định
    }
}