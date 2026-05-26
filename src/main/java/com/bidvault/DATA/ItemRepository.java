package com.bidvault.DATA;

import com.bidvault.ITEM_HIERACHY.Art;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import com.bidvault.ITEM_HIERACHY.Vehicle;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Xử lý toàn bộ thao tác CRUD với bảng {@code items} trong MySQL.
 *
 * <p>Cột {@code description} được dùng để lưu thông tin phụ (brand / artist / make)
 * tùy theo loại sản phẩm, vì bảng {@code items} dùng chung một schema cho mọi category.</p>
 */
public class ItemRepository {

    /** Kết nối JDBC tới database. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public ItemRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lấy toàn bộ danh sách sản phẩm, sắp xếp theo thời gian tạo mới nhất trước.
     *
     * @return danh sách tất cả {@link Item}
     */
    public List<Item> findAll() {
        List<Item> list = new ArrayList<>();
        String sql = "SELECT * FROM items ORDER BY created_at DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findAll: " + e.getMessage());
        }
        return list;
    }

    /**
     * Tìm một sản phẩm theo ID.
     *
     * @param id ID của sản phẩm cần tìm
     * @return {@link Item} tương ứng, hoặc {@code null} nếu không tồn tại
     */
    public Item findById(String id) {
        String sql = "SELECT * FROM items WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs);
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findById: " + e.getMessage());
        }
        return null;
    }

    /**
     * Lấy danh sách sản phẩm thuộc về một seller, sắp xếp theo thời gian tạo mới nhất trước.
     *
     * @param sellerId ID của seller
     * @return danh sách {@link Item} của seller
     */
    public List<Item> findBySeller(String sellerId) {
        List<Item> list = new ArrayList<>();
        String sql = "SELECT * FROM items WHERE seller_id = ? ORDER BY created_at DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sellerId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            System.err.println("[ItemRepo] findBySeller: " + e.getMessage());
        }
        return list;
    }

    /**
     * Chèn một sản phẩm mới vào bảng {@code items}.
     *
     * @param item sản phẩm cần lưu
     * @return chính object đầu vào nếu thành công, {@code null} nếu lỗi DB
     */
    public Item save(Item item) {
        String sql = """
            INSERT INTO items(id, name, category, start_price, seller_id, description)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getId());
            ps.setString(2, item.getName());
            ps.setString(3, item.getCategory() != null ? item.getCategory().name() : "OTHER");
            ps.setDouble(4, item.getStartPrice());
            ps.setString(5, item.getSellerId());
            ps.setString(6, item.getDescription() != null ? item.getDescription() : "");
            ps.executeUpdate();
            System.out.println("[ItemRepo] Saved: " + item.getName());
            return item;
        } catch (SQLException e) {
            System.err.println("[ItemRepo] save: " + e.getMessage());
            return null;
        }
    }

    /**
     * Cập nhật thông tin sản phẩm (tên, giá khởi điểm, mô tả, danh mục).
     *
     * @param item sản phẩm chứa dữ liệu cần cập nhật
     * @return {@code true} nếu cập nhật thành công ít nhất 1 hàng
     */
    public boolean update(Item item) {
        String sql = """
            UPDATE items SET name = ?, start_price = ?, description = ?, category = ?
            WHERE id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getName());
            ps.setDouble(2, item.getStartPrice());
            ps.setString(3, item.getDescription() != null ? item.getDescription() : "");
            ps.setString(4, item.getCategory() != null ? item.getCategory().name() : "OTHER");
            ps.setString(5, item.getId());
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
     *
     * @param id ID sản phẩm cần xóa
     * @return {@code true} nếu xóa thành công
     */
    public boolean delete(String id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[ItemRepo] delete: " + e.getMessage());
            return false;
        }
    }

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành subclass {@link Item} tương ứng
     * ({@link Electronics}, {@link Art}, hoặc {@link Vehicle}) dựa trên cột {@code category}.
     *
     * <p>Lưu ý: constructor của các subclass nhận tham số brand/artist/make thay vì description.
     * Do đó sau khi tạo object, cần gán lại {@code description} thực từ DB vào trường cha
     * bằng {@link Item#setDescription} để {@link Item#getDescription()} trả đúng mô tả
     * người dùng đã nhập.</p>
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return subclass {@link Item} tương ứng với category
     * @throws SQLException nếu có lỗi đọc dữ liệu từ ResultSet
     */
    private Item mapRow(ResultSet rs) throws SQLException {
        String id          = rs.getString("id");
        String name        = rs.getString("name");
        double startPrice  = rs.getDouble("start_price");
        String sellerId    = rs.getString("seller_id");
        String desc        = rs.getString("description");
        String catStr      = rs.getString("category");

        ItemCategory cat = ItemCategory.OTHER;
        try { cat = ItemCategory.valueOf(catStr); } catch (Exception ignored) {}

        // detail dùng cho constructor (brand/artist/make) — phải có giá trị
        String detail = (desc != null && !desc.isBlank()) ? desc : "N/A";

        Item item = switch (cat) {
            case ELECTRONICS -> new Electronics(id, name, startPrice, detail);
            case ART         -> new Art(id, name, startPrice, detail);
            case VEHICLE     -> new Vehicle(id, name, startPrice, detail);
            default          -> new Electronics(id, name, startPrice, detail);
        };

        // BUG FIX: constructor chỉ nhận brand/artist/make, không set Item.description.
        // Phải gán lại description thực từ DB vào trường cha Item.description
        // để getDescription() trả đúng mô tả người dùng nhập vào.
        item.setDescription(desc != null ? desc : "");
        item.setSellerId(sellerId);
        return item;
    }
}
