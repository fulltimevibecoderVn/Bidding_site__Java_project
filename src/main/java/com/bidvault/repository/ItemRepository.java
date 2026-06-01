package com.bidvault.repository;

import com.bidvault.domain.item.Art;
import com.bidvault.domain.item.Electronics;
import com.bidvault.domain.item.Item;
import com.bidvault.domain.item.ItemCategory;
import com.bidvault.domain.item.Vehicle;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ItemRepository {

    private final Connection conn;

    public ItemRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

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

    public boolean delete(String id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[ItemRepo] delete: " + e.getMessage());
            return false;
        }
    }

    private Item mapRow(ResultSet rs) throws SQLException {
        String id         = rs.getString("id");
        String name       = rs.getString("name");
        double startPrice = rs.getDouble("start_price");
        String sellerId   = rs.getString("seller_id");
        String desc       = rs.getString("description");
        String catStr     = rs.getString("category");

        ItemCategory cat = ItemCategory.OTHER;
        try { cat = ItemCategory.valueOf(catStr); } catch (Exception ignored) {}

        Item item = switch (cat) {
            case ELECTRONICS -> new Electronics(id, name, startPrice);
            case ART         -> new Art(id, name, startPrice);
            case VEHICLE     -> new Vehicle(id, name, startPrice);
            default          -> new Electronics(id, name, startPrice);
        };

        item.setDescription(desc != null ? desc : "");
        item.setSellerId(sellerId);

        return item;
    }
}
