package com.bidvault.DATA;

import com.bidvault.USER_HIERACHY.Bidder;
import com.bidvault.USER_HIERACHY.Seller;
import com.bidvault.USER_HIERACHY.Admin;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;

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




    // TÌM THEO USERNAME — dùng cho AuthService
    public User findByUsername(String username) {
        String sql = "SELECT * FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRowToUser(rs);
        } catch (SQLException e) {
            System.err.println("[UserRepo] findByUsername error: " + e.getMessage());
        }
        return null;
    }

    // TÌM THEO ID — dùng cho Admin hiển thị tên seller/winner
    public com.bidvault.USER_HIERACHY.User findById(String id) {
        String sql = "SELECT * FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRowToUser(rs);
        } catch (SQLException e) {
            System.err.println("[UserRepo] findById error: " + e.getMessage());
        }
        return null;
    }


    // LẤY TẤT CẢ USERS — dùng cho Admin
    public java.util.List<com.bidvault.USER_HIERACHY.User> findAll() {
        java.util.List<com.bidvault.USER_HIERACHY.User> list = new java.util.ArrayList<>();
        String sql = "SELECT * FROM users ORDER BY created_at DESC";
        try (java.sql.Statement st = conn.createStatement();
             java.sql.ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                com.bidvault.USER_HIERACHY.User u = mapRowToUser(rs);
                if (u != null) list.add(u);
            }
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] findAll error: " + e.getMessage());
        }
        return list;
    }

    // KHÓA / MỞ KHÓA USER — lưu vào DB
    public boolean setBanned(String userId, boolean banned) {
        // Cột is_banned đã có trong schema MySQL (DatabaseManager.initSchema)
        String sql = "UPDATE users SET is_banned = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, banned ? 1 : 0);
            ps.setString(2, userId);
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] setBanned error: " + e.getMessage());
            return false;
        }
    }

    // XÓA USER THEO ID
    public boolean deleteById(String userId) {
        String sql = "DELETE FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userId);
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] deleteById error: " + e.getMessage());
            return false;
        }
    }

    // CẬP NHẬT PROFILE — fullName và email
    public boolean updateProfile(String userId, String fullName, String email) {
        String sql = "UPDATE users SET full_name = ?, email = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, userId);
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] updateProfile error: " + e.getMessage());
            return false;
        }
    }

    // ĐỔI MẬT KHẨU — xác thực mật khẩu cũ trước khi đổi
    public boolean changePassword(String userId, String oldPasswordPlain, String newPasswordPlain) {
        // Xác nhận mật khẩu cũ đúng
        String checkSql = "SELECT password FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, userId);
            java.sql.ResultSet rs = ps.executeQuery();
            if (!rs.next()) return false;
            String storedHash = rs.getString("password");
            String oldHash    = DatabaseManager.hashPassword(oldPasswordPlain);
            if (!storedHash.equals(oldHash)) return false; // sai mật khẩu cũ
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changePassword check error: " + e.getMessage());
            return false;
        }
        // Cập nhật mật khẩu mới
        String updateSql = "UPDATE users SET password = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setString(1, DatabaseManager.hashPassword(newPasswordPlain));
            ps.setString(2, userId);
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changePassword update error: " + e.getMessage());
            return false;
        }
    }

    // ĐỔI ROLE — Admin đổi role user trong DB
    public boolean changeRole(String userId, com.bidvault.USER_HIERACHY.UserRole newRole) {
        String sql = "UPDATE users SET role = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newRole.name());
            ps.setString(2, userId);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) System.out.println("[UserRepo] Changed role of " + userId + " to " + newRole);
            return ok;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changeRole error: " + e.getMessage());
            return false;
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
        String email    = rs.getString("email");
        String fullName = rs.getString("full_name");
        String roleStr  = rs.getString("role");

        UserRole role = UserRole.valueOf(roleStr);

        User user = switch (role) {
            case BIDDER -> new Bidder(id, username, password);
            case SELLER -> new Seller(id, username, password);
            case ADMIN  -> new Admin(id, username, password);
        };

        if (email != null) user.setEmail(email);
        if (fullName != null) user.setFullName(fullName);

        try {
            int banned = rs.getInt("is_banned");
            user.setBanned(banned == 1);
        } catch (SQLException ignored) {}

        return user;
    }
}
