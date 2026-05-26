package com.bidvault.util;

import com.bidvault.database.DBConnection;

import java.sql.Connection;

/**
 * Tiện ích kiểm tra kết nối cơ sở dữ liệu.
 *
 * <p>Chạy thủ công để xác nhận DB có thể kết nối thành công không.
 * Không thuộc luồng chạy chính của ứng dụng.</p>
 *
 * <p>Cách chạy:</p>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.DatabaseTest"
 * </pre>
 */
public class DatabaseTest {

    /**
     * Điểm vào chương trình — mở kết nối DB và in kết quả ra console.
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        try (Connection conn = DBConnection.getConnection()) {
            System.out.println("Database connected successfully!");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
