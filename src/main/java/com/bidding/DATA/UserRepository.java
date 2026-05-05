package com.bidding.DATA;

import com.bidding.USER_HIERACHY.Bidder;
import com.bidding.USER_HIERACHY.Seller;
import com.bidding.USER_HIERACHY.Admin;
import com.bidding.USER_HIERACHY.User;
import com.bidding.USER_HIERACHY.UserRole;

import java.sql.*;
import java.util.UUID;

/**
 * UserRepository — thao tác CRUD bảng users trong SQLite.
 */
public class UserRepository {

    private final Connection conn;

    public UserRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }


    // LOGIN — trả về User nếu đúng, null nếu sai

    public User login(String username, String password) {
        String hashed = DatabaseManager.hashPassword(password);
        String sql = "SELECT * FROM users WHERE username = ? AND password = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, hashed);
            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                return mapRowToUser(rs);
            }
        } catch (SQLException e) {
            System.err.println("[UserRepo] Login error: " + e.getMessage());
        }
        return null; // sai username hoặc password
    }


    // REGISTER — trả về User mới, null nếu username đã tồn tại

    public User register(String username, String password, String email,
                         String fullName, UserRole role) {
        // Kiểm tra username đã tồn tại chưa
        if (existsByUsername(username)) {
            return null;
        }

        String id  = UUID.randomUUID().toString();
        String sql = "INSERT INTO users(id, username, password, email, full_name, role) VALUES(?,?,?,?,?,?)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.setString(2, username);
            ps.setString(3, DatabaseManager.hashPassword(password));
            ps.setString(4, email);
            ps.setString(5, fullName);
            ps.setString(6, role.name());
            ps.executeUpdate();

            System.out.println("[UserRepo] Registered: " + username + " as " + role);
            return login(username, password); // trả về user vừa tạo

        } catch (SQLException e) {
            System.err.println("[UserRepo] Register error: " + e.getMessage());
            return null;
        }
    }


    // CHECK USERNAME EXISTS

    public boolean existsByUsername(String username) {
        String sql = "SELECT COUNT(*) FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            return rs.next() && rs.getInt(1) > 0;
        } catch (SQLException e) {
            return false;
        }
    }


    // MAP ResultSet → User subclass

    private User mapRowToUser(ResultSet rs) throws SQLException {
        String id       = rs.getString("id");
        String username = rs.getString("username");
        String password = rs.getString("password"); // hashed — chỉ dùng nội bộ
        String fullName = rs.getString("full_name");
        String roleStr  = rs.getString("role");

        UserRole role = UserRole.valueOf(roleStr);

        return switch (role) {
            case BIDDER -> new Bidder(id, username, password);
            case SELLER -> new Seller(id, username, password);
            case ADMIN  -> new Admin(id, username, password);
        };
    }
}