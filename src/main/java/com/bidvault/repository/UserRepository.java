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
 * <p><b>Repository Pattern:</b> Tầng trung gian giữa domain (User) và database.
 * Controller và Service không gọi SQL trực tiếp — họ dùng UserRepository.
 * Điều này giúp thay đổi DB sau này mà không sửa code tầng trên.</p>
 *
 * <p><b>Chức năng:</b> Đăng nhập, đăng ký, tìm kiếm, cập nhật thông tin,
 * đổi mật khẩu, khóa/mở khóa, đổi role.</p>
 *
 * <p><b>OOP — Polymorphism:</b> {@code mapRowToUser()} đọc cột {@code role}
 * và tạo đúng subclass (Bidder/Seller/Admin) thay vì luôn trả về User.</p>
 */
public class UserRepository {

    /**
     * Kết nối JDBC tới database — lấy từ DatabaseManager (Singleton).
     * Dùng chung connection thay vì mỗi Repository tạo connection riêng.
     */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     * Constructor này được gọi khi AuthService, UserManagementController cần thao tác với user.
     */
    public UserRepository() {
        this.conn = DatabaseManager.getInstance().getConnection(); // Lấy connection Singleton
    }

    /**
     * Xác thực đăng nhập: hash mật khẩu đầu vào rồi so khớp với bảng {@code users}.
     *
     * <p><b>Bảo mật:</b> Mật khẩu plain text được hash SHA-256 trước khi so sánh.
     * DB không bao giờ thấy mật khẩu gốc — chỉ so hash với hash.</p>
     *
     * @param username tên đăng nhập
     * @param password mật khẩu plain text (sẽ được hash trước khi so sánh)
     * @return {@link User} (Bidder/Seller/Admin) nếu xác thực thành công, {@code null} nếu sai
     */
    public User login(String username, String password) {
        String hashed = DatabaseManager.hashPassword(password); // Hash password trước khi query
        String sql = "SELECT * FROM users WHERE username = ? AND password = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username); // Tham số 1: username
            ps.setString(2, hashed);  // Tham số 2: password đã hash (không dùng plain text)
            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                return mapRowToUser(rs); // Chuyển row thành đúng subclass (Bidder/Seller/Admin)
            }
        } catch (SQLException e) {
            System.err.println("[UserRepo] Login error: " + e.getMessage());
        }
        return null; // Không tìm thấy hoặc có lỗi → trả null
    }

    /**
     * Đăng ký tài khoản mới.
     *
     * <p><b>Luồng xử lý:</b>
     * <pre>
     *   1. Kiểm tra username chưa tồn tại trong DB (existsByUsername)
     *   2. Sinh UUID mới cho user
     *   3. Hash password trước khi lưu
     *   4. INSERT vào bảng users
     *   5. Gọi login() để trả về User object đầy đủ thông tin
     * </pre>
     * </p>
     *
     * @param username tên đăng nhập mới — phải chưa tồn tại trong DB
     * @param password mật khẩu plain text — sẽ được hash SHA-256
     * @param email    địa chỉ email
     * @param fullName họ tên đầy đủ
     * @param role     vai trò: BIDDER / SELLER / ADMIN
     * @return {@link User} vừa tạo, hoặc {@code null} nếu username đã tồn tại hoặc lỗi DB
     */
    public User register(String username, String password, String email,
                         String fullName, UserRole role) {
        // Kiểm tra trùng username — không cho đăng ký 2 tài khoản cùng username
        if (existsByUsername(username)) {
            return null; // Username đã tồn tại → từ chối đăng ký
        }

        String id  = UUID.randomUUID().toString(); // Sinh UUID duy nhất cho user mới
        String sql = "INSERT INTO users(id, username, password, email, full_name, role) VALUES(?,?,?,?,?,?)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);                                   // UUID mới sinh
            ps.setString(2, username);                             // Tên đăng nhập
            ps.setString(3, DatabaseManager.hashPassword(password)); // Hash password SHA-256
            ps.setString(4, email);                                // Email
            ps.setString(5, fullName);                             // Họ tên
            ps.setString(6, role.name());                          // "BIDDER", "SELLER", hoặc "ADMIN"
            ps.executeUpdate(); // Thực thi INSERT

            System.out.println("[UserRepo] Registered: " + username + " as " + role);

            // Sau INSERT, gọi login() để lấy lại User object đầy đủ từ DB
            return login(username, password);

        } catch (SQLException e) {
            System.err.println("[UserRepo] Register error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Tìm user theo username (không cần mật khẩu).
     * Dùng bởi AuthService, ClientHandler để tải thông tin user.
     *
     * @param username tên đăng nhập cần tìm
     * @return {@link User} tương ứng, hoặc {@code null} nếu không tồn tại
     */
    public User findByUsername(String username) {
        String sql = "SELECT * FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRowToUser(rs); // Chuyển row thành User subclass
        } catch (SQLException e) {
            System.err.println("[UserRepo] findByUsername error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Tìm user theo ID (UUID).
     * Dùng khi cần load thông tin user từ auction's currentWinnerId.
     *
     * @param id ID (UUID) của user cần tìm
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
     * Dùng bởi AdminAuctionsController / UserManagementController để hiển thị danh sách.
     *
     * <p>Có fallback: nếu ORDER BY created_at thất bại (cột không có index),
     * thử lại với ORDER BY username.</p>
     *
     * @return danh sách tất cả user (rỗng nếu có lỗi hoặc bảng rỗng)
     */
    public java.util.List<User> findAll() {
        java.util.List<User> list = new java.util.ArrayList<>();
        String sql = "SELECT * FROM users ORDER BY created_at DESC"; // Mới nhất lên đầu

        try (java.sql.Statement st = conn.createStatement();
             java.sql.ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                User u = mapRowToUser(rs);
                if (u != null) list.add(u); // Bỏ qua row null (lỗi parse)
            }
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] findAll primary query failed, trying fallback: " + e.getMessage());

            // Fallback: sắp xếp theo username thay vì created_at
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
     * Admin gọi khi nhấn "Ban" / "Unban" trong UserManagementController.
     *
     * @param userId ID user cần thay đổi
     * @param banned {@code true} để khóa, {@code false} để mở khóa
     * @return {@code true} nếu cập nhật thành công (ít nhất 1 row bị thay đổi)
     */
    public boolean setBanned(String userId, boolean banned) {
        String sql = "UPDATE users SET is_banned = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, banned ? 1 : 0); // MySQL dùng TINYINT: 1=bị khóa, 0=bình thường
            ps.setString(2, userId);
            return ps.executeUpdate() > 0; // > 0 nếu UPDATE thành công
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] setBanned error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Xóa vĩnh viễn một tài khoản user khỏi DB theo ID.
     * Admin gọi khi xác nhận xóa tài khoản trong UserManagementController.
     *
     * @param userId ID user cần xóa
     * @return {@code true} nếu xóa thành công
     */
    public boolean deleteById(String userId) {
        String sql = "DELETE FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userId);
            return ps.executeUpdate() > 0; // > 0 nếu có row bị xóa
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] deleteById error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Cập nhật họ tên và email của user.
     * Được gọi khi user nhấn "Lưu" trong ProfileController.
     *
     * @param userId   ID user cần cập nhật
     * @param fullName họ tên mới
     * @param email    email mới
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean updateProfile(String userId, String fullName, String email) {
        String sql = "UPDATE users SET full_name = ?, email = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fullName); // Họ tên mới
            ps.setString(2, email);   // Email mới
            ps.setString(3, userId);  // Điều kiện WHERE
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] updateProfile error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Đổi mật khẩu user sau khi xác nhận mật khẩu cũ đúng.
     *
     * <p><b>Luồng:</b>
     * <pre>
     *   1. Lấy hash mật khẩu hiện tại từ DB
     *   2. So sánh với hash của oldPasswordPlain
     *   3. Nếu khớp → UPDATE hash mới vào DB
     *   4. Nếu không khớp → trả false (sai mật khẩu cũ)
     * </pre>
     * </p>
     *
     * @param userId           ID user
     * @param oldPasswordPlain mật khẩu cũ plain text — dùng để xác nhận
     * @param newPasswordPlain mật khẩu mới plain text — sẽ được hash trước khi lưu
     * @return {@code true} nếu đổi mật khẩu thành công
     */
    public boolean changePassword(String userId, String oldPasswordPlain, String newPasswordPlain) {
        // Bước 1: Lấy hash mật khẩu hiện tại từ DB để xác nhận
        String checkSql = "SELECT password FROM users WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, userId);
            java.sql.ResultSet rs = ps.executeQuery();
            if (!rs.next()) return false; // User không tồn tại
            String storedHash = rs.getString("password");               // Hash hiện tại trong DB
            String oldHash    = DatabaseManager.hashPassword(oldPasswordPlain); // Hash của input cũ
            if (!storedHash.equals(oldHash)) return false; // Sai mật khẩu cũ → từ chối
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changePassword check error: " + e.getMessage());
            return false;
        }

        // Bước 2: Cập nhật hash mới vào DB
        String updateSql = "UPDATE users SET password = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setString(1, DatabaseManager.hashPassword(newPasswordPlain)); // Hash mật khẩu mới
            ps.setString(2, userId);
            return ps.executeUpdate() > 0;
        } catch (java.sql.SQLException e) {
            System.err.println("[UserRepo] changePassword update error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Thay đổi role của user trong DB.
     * Admin gọi khi muốn đổi BIDDER ↔ SELLER qua UserManagementController.
     *
     * @param userId  ID user cần thay đổi role
     * @param newRole role mới cần gán
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean changeRole(String userId, UserRole newRole) {
        String sql = "UPDATE users SET role = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newRole.name()); // "BIDDER", "SELLER", "ADMIN"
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
     * Dùng trong register() để ngăn trùng username.
     *
     * @param username tên đăng nhập cần kiểm tra
     * @return {@code true} nếu username đã có người dùng
     */
    public boolean existsByUsername(String username) {
        String sql = "SELECT COUNT(*) FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            return rs.next() && rs.getInt(1) > 0; // COUNT(*) > 0 → username đã tồn tại
        } catch (SQLException e) {
            return false; // Lỗi DB → coi như không tồn tại (cho đăng ký tiếp)
        }
    }

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành subclass {@link User} tương ứng.
     *
     * <p><b>OOP — Polymorphism:</b> Đọc cột {@code role} → tạo đúng subclass:
     * "BIDDER" → Bidder, "SELLER" → Seller, "ADMIN" → Admin.
     * Sau đó gán email, fullName, isBanned chung cho mọi loại.</p>
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return subclass {@link User} tương ứng với role trong DB
     * @throws SQLException nếu có lỗi đọc các cột bắt buộc (id, username, password, role)
     */
    private User mapRowToUser(ResultSet rs) throws SQLException {
        // Đọc các cột bắt buộc
        String id       = rs.getString("id");
        String username = rs.getString("username");
        String password = rs.getString("password"); // Đây là hash SHA-256, không phải plain text
        String email    = rs.getString("email");
        String fullName = rs.getString("full_name");
        String roleStr  = rs.getString("role");

        UserRole role = parseRole(roleStr); // Chuyển chuỗi "BIDDER" thành enum UserRole.BIDDER

        // Tạo đúng subclass theo role — OOP Polymorphism
        User user = switch (role) {
            case BIDDER -> new Bidder(id, username, password); // Bidder: có bidHistory, balance, autoBids
            case SELLER -> new Seller(id, username, password); // Seller: có itemsForSale, revenue
            case ADMIN  -> new Admin(id, username, password);  // Admin: có permissions
        };

        // Gán thông tin tùy chọn (có thể null trong DB)
        if (email != null) user.setEmail(email);
        if (fullName != null) user.setFullName(fullName);

        // Đọc trạng thái ban (TINYINT) — bắt exception nếu cột không tồn tại (DB cũ)
        try {
            int banned = rs.getInt("is_banned");
            user.setBanned(banned == 1); // 1 = bị khóa, 0 = bình thường
        } catch (SQLException ignored) {} // Bỏ qua nếu cột chưa có (schema cũ)

        return user;
    }

    /**
     * Chuyển chuỗi role lưu trong DB sang enum {@link UserRole} một cách an toàn.
     * Hỗ trợ cả chữ hoa lẫn chữ thường (toUpperCase()).
     *
     * @param roleStr chuỗi role đọc từ DB ("ADMIN", "SELLER", "BIDDER", hoặc null)
     * @return enum {@link UserRole} tương ứng, mặc định {@link UserRole#BIDDER} nếu không nhận ra
     */
    private static UserRole parseRole(String roleStr) {
        if (roleStr == null) return UserRole.BIDDER; // null → mặc định là BIDDER
        return switch (roleStr.toUpperCase()) {
            case "ADMIN"  -> UserRole.ADMIN;
            case "SELLER" -> UserRole.SELLER;
            default       -> UserRole.BIDDER; // Mọi giá trị không nhận ra → BIDDER
        };
    }
}
