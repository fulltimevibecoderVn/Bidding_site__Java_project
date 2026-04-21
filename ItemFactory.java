import java.util.Map;

/**
 * Factory class dùng để tạo các đối tượng Item dựa trên ItemCategory.
 * Áp dụng Factory Method pattern:
 * - Ẩn việc khởi tạo object (new)
 * - Client chỉ cần gọi createItem()
 */
class ItemFactory {

    /**
     * Factory Method chính.
     *
     * @param category    loại item (ELECTRONICS, ART, VEHICLE)
     * @param name        tên item
     * @param startPrice  giá khởi điểm
     * @param params      tham số bổ sung (dùng Map cho linh hoạt)
     * @return            đối tượng Item tương ứng
     */
    public static Item createItem(ItemCategory category,
                                 String name,
                                 double startPrice,
                                 Map<String, Object> params) {

        // Dùng switch để quyết định tạo loại object nào
        switch (category) {

            case ELECTRONICS:
                // Nếu là ELECTRONICS → gọi hàm tạo Electronics
                return createElectronics(name, startPrice, params);

            case ART:
                // Nếu là ART → gọi hàm tạo Art
                return createArt(name, startPrice, params);

            case VEHICLE:
                // Nếu là VEHICLE → gọi hàm tạo Vehicle
                return createVehicle(name, startPrice, params);

            default:
                // Nếu category không hợp lệ → ném lỗi
                throw new IllegalArgumentException("Unknown category");
        }
    }

    /**
     * Tạo đối tượng Electronics.
     * Method này private vì chỉ dùng nội bộ trong factory.
     */
    private static Electronics createElectronics(String name,
                                                 double startPrice,
                                                 Map<String, Object> params) {

        // Lấy giá trị "brand" từ params và ép kiểu về String
        String brand = (String) params.get("brand");

        // Tạo object Electronics với dữ liệu đã lấy
        return new Electronics(name, startPrice, brand);
    }

    /**
     * Tạo đối tượng Art.
     */
    private static Art createArt(String name,
                                double startPrice,
                                Map<String, Object> params) {

        // Lấy "artist" từ params
        String artist = (String) params.get("artist");

        // Trả về object Art
        return new Art(name, startPrice, artist);
    }

    /**
     * Tạo đối tượng Vehicle.
     */
    private static Vehicle createVehicle(String name,
                                         double startPrice,
                                         Map<String, Object> params) {

        // Lấy "year" từ params và ép kiểu về int
        int year = (int) params.get("year");

        // Tạo object Vehicle
        return new Vehicle(name, startPrice, year);
    }
}