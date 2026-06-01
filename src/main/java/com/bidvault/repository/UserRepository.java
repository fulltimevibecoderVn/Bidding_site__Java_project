package com.bidvault.repository;

import com.bidvault.domain.user.Admin;
import com.bidvault.domain.user.Bidder;
import com.bidvault.domain.user.Seller;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;

import java.sql.*;
import java.util.UUID;

public class UserRepository {

    private final Connection conn;

    public UserRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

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

    private static UserRole parseRole(String roleStr) {
        if (roleStr == null) return UserRole.BIDDER;
        return switch (roleStr.toUpperCase()) {
            case "ADMIN"  -> UserRole.ADMIN;
            case "SELLER" -> UserRole.SELLER;
            default       -> UserRole.BIDDER;
        };
    }
}
