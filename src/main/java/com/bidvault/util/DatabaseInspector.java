package com.bidvault.util;

import com.bidvault.database.DBConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Tiện ích kiểm tra nhanh dữ liệu bảng {@code users} trong cơ sở dữ liệu.
 *
 * <p>In tất cả bản ghi users ra console để debug.
 * Không thuộc luồng chạy chính của ứng dụng.</p>
 *
 * <p>Cách chạy:</p>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.DatabaseInspector"
 * </pre>
 */
public class DatabaseInspector {

    /**
     * Điểm vào chương trình — truy vấn toàn bộ bảng users và in từng bản ghi.
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            ResultSet rs = stmt.executeQuery("SELECT * FROM users");
            while (rs.next()) {
                System.out.println("ID: "       + rs.getInt("id"));
                System.out.println("USERNAME: " + rs.getString("username"));
                System.out.println("PASSWORD: " + rs.getString("password"));
                System.out.println("ROLE: "     + rs.getString("role"));
                System.out.println("----------------");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
