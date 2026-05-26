package com.bidvault.util;

import com.bidvault.database.DBConnection;
import com.bidvault.security.PasswordUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;

/**
 * Tiện ích chèn một user test vào cơ sở dữ liệu.
 *
 * <p>Dùng để nhanh chóng tạo tài khoản test khi DB còn trống.
 * Không thuộc luồng chạy chính của ứng dụng.</p>
 *
 * <p>Cách chạy:</p>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.InsertTestUser"
 * </pre>
 */
public class InsertTestUser {

    /**
     * Điểm vào chương trình — insert user "testuser" với mật khẩu "123" (đã hash).
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        String sql = "INSERT INTO users (id, username, password, role) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, 999);
            ps.setString(2, "testuser");
            ps.setString(3, PasswordUtil.hashPassword("123"));
            ps.setString(4, "USER");
            ps.executeUpdate();
            System.out.println("Test user inserted!");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
