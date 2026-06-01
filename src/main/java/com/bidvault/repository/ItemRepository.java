package com.bidvault.repository;

import com.bidvault.domain.item.Art;
import com.bidvault.domain.item.Electronics;
import com.bidvault.domain.item.Item;
import com.bidvault.domain.item.ItemCategory;
import com.bidvault.domain.item.Vehicle;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Xử lý toàn bộ thao tác CRUD với bảng {@code items} trong MySQL.
 *
 * <p><b>Repository Pattern:</b> Cung cấp phương thức tìm kiếm, lưu, cập nhật, xóa Item.
 * Tầng service (AuctionService) gọi ItemRepository thay vì viết SQL trực tiếp.</p>
 *
 * <p><b>Single Table Inheritance:</b> Tất cả Electronics, Art, Vehicle đều lưu
 * vào 1 bảng {@code items}. Cột {@code category} để phân biệt loại.
 * Cột {@code description} lưu thông tin đặc thù (brand/artist/make)
 * được tạo ra bởi {@code item.getSpecificDetails()}.</p>
 *
 * <p><b>OOP — Polymorphism:</b> {@code mapRow()} đọc cột category và tạo
 * đúng subclass (Electronics/Art/Vehicle) qua switch expression.</p>
 */
public class ItemRepository {

    /** Kết nối JDBC tới database — lấy từ DatabaseManager Singleton. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public ItemRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lấy toàn bộ danh sách sản phẩm, sắp xếp theo thời gian tạo mới nhất trước.
     * Dùng bởi AuctionService.createAuction() và ManageItemsController.
     *
     * @return danh sách tất cả {@link Item} (rỗng nếu bảng trống hoặc lỗi)
     */
    public List<Item> findAll() {
        List<Item> list = new ArrayList<>();
        String sql = "SELECT * FROM items ORDER BY created_at DESC"; // Mới nhất lên đầu
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs)); // Mỗi row → 1 Item subclass
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findAll: " + e.getMessage());
        }
        return list;
    }

    /**
     * Tìm một sản phẩm theo ID.
     * Dùng khi cần load thông tin chi tiết item từ ID của auction.
     *
     * @param id ID (UUID) của sản phẩm cần tìm
     * @return {@link Item} tương ứng (Electronics/Art/Vehicle), hoặc {@code null}
     */
    public Item findById(String id) {
        String sql = "SELECT * FROM items WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs); // Chuyển row thành đúng Item subclass
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findById: " + e.getMessage());
        }
        return null;
    }

    /**
     * Lấy danh sách sản phẩm thuộc về một seller cụ thể.
     * Dùng bởi ManageItemsController để Seller xem và quản lý sản phẩm của mình.
     *
     * @param sellerId ID của seller
     * @return danh sách {@link Item} của seller (mới nhất lên đầu)
     */
    public List<Item> findBySeller(String sellerId) {
        List<Item> list = new ArrayList<>();
        String sql = "SELECT * FROM items WHERE seller_id = ? ORDER BY created_at DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sellerId); // Lọc theo seller_id
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findBySeller: " + e.getMessage());
        }
        return list;
    }

    /**
     * Chèn một sản phẩm mới vào bảng {@code items}.
     * Được gọi bởi AuctionService.createAuction() sau khi ItemFactory tạo Item object.
     *
     * @param item sản phẩm cần lưu — phải có id, name, category, startPrice, sellerId
     * @return chính object đầu vào nếu INSERT thành công, {@code null} nếu lỗi DB
     */
    public Item save(Item item) {
        String sql = """
            INSERT INTO items(id, name, category, start_price, seller_id, description)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getId());      // UUID của item
            ps.setString(2, item.getName());    // Tên sản phẩm
            // Category enum → chuỗi ("ELECTRONICS", "ART", "VEHICLE") — mặc định "OTHER" nếu null
            ps.setString(3, item.getCategory() != null ? item.getCategory().name() : "OTHER");
            ps.setDouble(4, item.getStartPrice()); // Giá khởi điểm
            ps.setString(5, item.getSellerId());   // ID seller chủ sở hữu
            // Description: thông tin đặc thù (brand/artist/make) hoặc rỗng
            ps.setString(6, item.getDescription() != null ? item.getDescription() : "");
            ps.executeUpdate();
            System.out.println("[ItemRepo] Saved: " + item.getName());
            return item; // Trả lại chính object đầu vào
        } catch (SQLException e) {
            System.err.println("[ItemRepo] save: " + e.getMessage());
            return null;
        }
    }

    /**
     * Cập nhật thông tin sản phẩm (tên, giá khởi điểm, mô tả, danh mục).
     * Dùng khi Seller edit item trong AuctionListController.showEditDialog().
     *
     * @param item sản phẩm với dữ liệu đã cập nhật — id dùng làm điều kiện WHERE
     * @return {@code true} nếu UPDATE thành công ít nhất 1 row
     */
    public boolean update(Item item) {
        String sql = """
            UPDATE items SET name = ?, start_price = ?, description = ?, category = ?
            WHERE id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getName());       // Tên mới
            ps.setDouble(2, item.getStartPrice()); // Giá khởi điểm mới
            // Mô tả mới (có thể rỗng nhưng không null)
            ps.setString(3, item.getDescription() != null ? item.getDescription() : "");
            // Danh mục — dùng name() để lấy chuỗi enum
            ps.setString(4, item.getCategory() != null ? item.getCategory().name() : "OTHER");
            ps.setString(5, item.getId()); // Điều kiện WHERE
            int rows = ps.executeUpdate();
            System.out.println("[ItemRepo] Updated: " + item.getName());
            return rows > 0;
        } catch (SQLException e) {
            System.err.println("[ItemRepo] update error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Xóa một sản phẩm khỏi DB theo ID.
     * Dùng bởi AuctionListController.showDeleteConfirm() khi Seller xóa phiên + item.
     *
     * @param id ID (UUID) sản phẩm cần xóa
     * @return {@code true} nếu có row bị xóa
     */
    public boolean delete(String id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0; // > 0 nếu xóa thành công
        } catch (SQLException e) {
            System.err.println("[ItemRepo] delete: " + e.getMessage());
            return false;
        }
    }

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành subclass {@link Item} tương ứng.
     *
     * <p><b>Logic mapping:</b>
     * <ul>
     *   <li>Đọc cột {@code category} → parse thành {@link ItemCategory}</li>
     *   <li>Đọc cột {@code description} → dùng làm tham số đặc thù (brand/artist/make)</li>
     *   <li>Switch trên category → tạo Electronics, Art, hoặc Vehicle</li>
     *   <li>Gán thêm description và sellerId</li>
     * </ul>
     * </p>
     *
     * <p><b>Lưu ý:</b> Cột {@code description} vừa là "mô tả chung" vừa là "thông số đặc thù".
     * Ví dụ Electronics: description = "Brand: Apple | Model: MacBook Pro M3 | Warranty: 12 | Condition: Mới"</p>
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return subclass {@link Item} (Electronics/Art/Vehicle) với đủ thông tin
     * @throws SQLException nếu có lỗi đọc dữ liệu từ ResultSet
     */
    private Item mapRow(ResultSet rs) throws SQLException {
        String id         = rs.getString("id");
        String name       = rs.getString("name");
        double startPrice = rs.getDouble("start_price");
        String sellerId   = rs.getString("seller_id");
        String desc       = rs.getString("description"); // Thông tin đặc thù lưu trong description
        String catStr     = rs.getString("category");    // "ELECTRONICS", "ART", "VEHICLE"

        // Parse category enum — mặc định OTHER nếu giá trị không hợp lệ
        ItemCategory cat = ItemCategory.OTHER;
        try { cat = ItemCategory.valueOf(catStr); } catch (Exception ignored) {}

        Item item = switch (cat) {
            case ELECTRONICS -> new Electronics(id, name, startPrice);
            case ART         -> new Art(id, name, startPrice);
            case VEHICLE     -> new Vehicle(id, name, startPrice);
            default          -> new Electronics(id, name, startPrice);
        };

        // Gán lại description đầy đủ (bao gồm cả brand/artist/make và thông tin khác)
        item.setDescription(desc != null ? desc : "");
        item.setSellerId(sellerId); // Gán chủ sở hữu

        return item;
    }
}
