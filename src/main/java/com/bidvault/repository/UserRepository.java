package com.bidvault.repository;

import com.bidvault.domain.user.Admin;
import com.bidvault.domain.user.Bidder;
import com.bidvault.domain.user.Seller;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;

import java.sql.*;
import java.util.UUID;

/**
 * Xử lý toàn bộ thao tác CRUD với bảng {@code users} trong MySQL.
 *
 * <p>Cung cấp đăng nhập, đăng ký, tra cứu, cập nhật thông tin, đổi mật khẩu,
 * khóa/mở khóa và quản lý role; chuyển đổi {@link ResultSet} thành subclass
 * {@link User} phù hợp ({@link Bidder}, {@link Seller}, {@link Admin})
 * dựa trên cột {@code role} trong DB.</p>
 */
public class UserRepository {

    /** Kết nối JDBC tới database. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public UserRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Xác thực đăng nhập: hash mật khẩu đầu vào rồi so khớp với bảng {@code users}.
     *
     * @param username tên đăng nhập
     * @param password mật khẩu plain text
     * @return {@link User} tương ứng nếu xác thực thành công, {@code null} nếu sai thông tin
     */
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
        return null;
    }

    /**
     * Đăng ký tài khoản mới: kiểm tra username chưa tồn tại, hash mật khẩu, chèn vào DB,
     * sau đó gọi lại {@link #login} để trả về {@link User} đầy đủ thông tin.
     *
     * @param username tên đăng nhập mới
     * @param password mật khẩu plain text
     * @param email    địa chỉ email
     * @param fullName họ tên đầy đủ
     * @param role     vai trò tài khoản
     * @return {@link User} vừa tạo, hoặc {@code null} nếu username đã tồn tại hoặc lỗi DB
     */
    public User register(String username, String password, String email,
                         String fullName, UserRole role) {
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
            return login(username, password);

        } catch (SQLException e) {
            System.err.println("[UserRepo] Register error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Tìm user theo username.
     *
     * @param username tên đăng nhập cần tìm
     * @return {@link User} tương ứng, hoặc {@code null} nếu không tồn tại
     */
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

    /**
     * Tìm user theo ID.
     *
     * @param id ID của user cần tìm
     * @return {@link User} tương ứng, hoặc {@code null} nếu không tồn tại
     */
    public User findById(String id) {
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

    /**
     * Lấy toàn bộ danh sách user, sắp xếp theo {@code created_at} giảm dần.
     *
     * @return danh sách tất cả user
     */
    public java.util.List<User> findAll() {
        java.util.List<User> list = new java.util.ArrayList<>();
        String sql = "SELECT * FROM users ORDER BY created_at DESC";
        try (java.sql.Statement st = conn.createStatement();
             java.sql.ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                User u = mapRowToUser(rs);
                if (u != null) list.add(u);
            }
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] findAll primary query failed, trying fallback: " + e.getMessage());
            String fallbackSql = "SELECT * FROM users ORDER BY username";
            try (java.sql.Statement st = conn.createStatement();
                 java.sql.ResultSet rs = st.executeQuery(fallbackSql)) {
                while (rs.next()) {
                    User u = mapRowToUser(rs);
                    if (u != null) list.add(u);
                }
            } catch (java.sql.SQLException fallbackError) {
                System.err.println("[UserRepo] findAll fallback error: " + fallbackError.getMessage());
            }
        }
        return list;
    }

    /**
     * Khóa hoặc mở khóa tài khoản user.
     *
     * @param userId ID user cần thay đổi
     * @param banned {@code true} để khóa, {@code false} để mở khóa
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean setBanned(String userId, boolean banned) {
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

    /**
     * Xóa vĩnh viễn một tài khoản user khỏi DB theo ID.
     *
     * @param userId ID user cần xóa
     * @return {@code true} nếu xóa thành công
     */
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

    /**
     * Cập nhật họ tên và email của user.
     *
     * @param userId   ID user cần cập nhật
     * @param fullName họ tên mới
     * @param email    email mới
     * @return {@code true} nếu cập nhật thành công
     */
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

    /**
     * Đổi mật khẩu: xác nhận mật khẩu cũ khớp với hash trong DB trước,
     * sau đó mới cập nhật hash mới.
     *
     * @param userId           ID user
     * @param oldPasswordPlain mật khẩu cũ (plain text)
     * @param newPasswordPlain mật khẩu mới (plain text)
     * @return {@code true} nếu đổi mật khẩu thành công
     */
    public boolean changePassword(String userId, String oldPasswordPlain, String newPasswordPlain) {
        String checkSql = "SELECT password FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, userId);
            java.sql.ResultSet rs = ps.executeQuery();
            if (!rs.next()) return false;
            String storedHash = rs.getString("password");
            String oldHash    = DatabaseManager.hashPassword(oldPasswordPlain);
            if (!storedHash.equals(oldHash)) return false;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changePassword check error: " + e.getMessage());
            return false;
        }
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

    /**
     * Thay đổi role của user trong DB.
     *
     * @param userId  ID user cần thay đổi role
     * @param newRole role mới cần gán
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean changeRole(String userId, UserRole newRole) {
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

    /**
     * Kiểm tra username đã tồn tại trong DB chưa.
     *
     * @param username tên đăng nhập cần kiểm tra
     * @return {@code true} nếu username đã được sử dụng
     */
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

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành subclass {@link User} tương ứng.
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return subclass {@link User} tương ứng
     * @throws SQLException nếu có lỗi đọc các cột bắt buộc
     */
    private User mapRowToUser(ResultSet rs) throws SQLException {
        String id       = rs.getString("id");
        String username = rs.getString("username");
        String password = rs.getString("password");
        String email    = rs.getString("email");
        String fullName = rs.getString("full_name");
        String roleStr  = rs.getString("role");

        UserRole role = parseRole(roleStr);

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

    /**
     * Chuyển chuỗi role lưu trong DB sang enum {@link UserRole} một cách an toàn.
     *
     * @param roleStr chuỗi role đọc từ DB
     * @return enum {@link UserRole} tương ứng, mặc định {@link UserRole#BIDDER}
     */
    private static UserRole parseRole(String roleStr) {
        if (roleStr == null) return UserRole.BIDDER;
        return switch (roleStr.toUpperCase()) {
            case "ADMIN"  -> UserRole.ADMIN;
            case "SELLER" -> UserRole.SELLER;
            default       -> UserRole.BIDDER;
        };
    }
}
