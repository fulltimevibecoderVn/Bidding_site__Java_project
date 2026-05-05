package com.bidding.DATA;

import com.bidding.USER_HIERACHY.UserRole;

import java.sql.*;

/**
 * DatabaseManager — Singleton quản lý kết nối SQLite.
 *
 * Schema:
 *   users    (id, username, password, email, full_name, role)
 *   items    (id, name, category, start_price, seller_id)
 *   auctions (id, item_id, start_time, end_time, status, current_price)
 *   bids     (id, auction_id, bidder_id, amount, timestamp)
 */
public class DatabaseManager {

    // Singleton : chỉ có 1 databasemanager duy nhất
    private static DatabaseManager instance;

    // File SQLite đặt trong thư mục chạy của app
    private static final String DB_URL = "jdbc:sqlite:auction_system.db";

    private Connection connection; // object kết nối database


    // SINGLETON

    private DatabaseManager() {
        connect(); // kết nối với cơ sở dữ liệu
        initSchema(); // tạo bảng nếu chưa có
        seedDefaultAdmin(); // tạo admin mặc định
    }

    public static DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    // CONNECTION


    private void connect() {
        try {
            // Load SQLite JDBC driver
            Class.forName("org.sqlite.JDBC"); // load driver SQLite, thiếu dependency = crash
            connection = DriverManager.getConnection(DB_URL); // tạo kết nối tới file .db
            connection.setAutoCommit(true); // mỗi lệnh SQL tự commit (không cần transaction thủ công

            // Bật foreign keys
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
                st.execute("PRAGMA journal_mode = WAL");
            }

            System.out.println("[DB] Connected: " + DB_URL);

        } catch (ClassNotFoundException e) {
            throw new RuntimeException("[DB] SQLite JDBC driver not found! Thêm dependency vào pom.xml", e);
        } catch (SQLException e) {
            throw new RuntimeException("[DB] Cannot connect to SQLite: " + e.getMessage(), e);
        }
    }

    public Connection getConnection() {
        try {
            if (connection == null || connection.isClosed()) {
                connect();
            }
        } catch (SQLException e) {
            connect();
        }
        return connection;
    }


    // SCHEMA INIT: schema là bản thiết kế của dâta base

    private void initSchema() {
        String[] ddl = {
                // users
                """
            CREATE TABLE IF NOT EXISTS users (
                id        TEXT PRIMARY KEY,
                username  TEXT NOT NULL UNIQUE,
                password  TEXT NOT NULL,
                email     TEXT,
                full_name TEXT,
                role      TEXT NOT NULL DEFAULT 'BIDDER',
                created_at TEXT DEFAULT (datetime('now'))
            )
            """,

                // items
                """
            CREATE TABLE IF NOT EXISTS items (
                id          TEXT PRIMARY KEY,
                name        TEXT NOT NULL,
                category    TEXT,
                start_price REAL NOT NULL DEFAULT 0,
                seller_id   TEXT,
                created_at  TEXT DEFAULT (datetime('now'))
            )
            """,

                // auctions
                """
            CREATE TABLE IF NOT EXISTS auctions (
                id            TEXT PRIMARY KEY,
                item_id       TEXT NOT NULL,
                start_time    TEXT,
                end_time      TEXT,
                status        TEXT NOT NULL DEFAULT 'PENDING',
                current_price REAL NOT NULL DEFAULT 0,
                created_at    TEXT DEFAULT (datetime('now'))
            )
            """,

                // bids
                """
            CREATE TABLE IF NOT EXISTS bids (
                id         TEXT PRIMARY KEY,
                auction_id TEXT NOT NULL,
                bidder_id  TEXT NOT NULL,
                amount     REAL NOT NULL,
                timestamp  TEXT DEFAULT (datetime('now'))
            )
            """
        };

        try (Statement st = connection.createStatement()) {
            for (String sql : ddl) {
                st.execute(sql);
            }
            System.out.println("[DB] Schema initialized.");
        } catch (SQLException e) {
            throw new RuntimeException("[DB] Schema init failed: " + e.getMessage(), e);
        }
    }


    // SEED — tạo admin mặc định nếu chưa có user nào


    private void seedDefaultAdmin() {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COUNT(*) FROM users")) {
            ResultSet rs = ps.executeQuery();
            if (rs.next() && rs.getInt(1) == 0) {
                // Chưa có user nào → tạo admin mặc định
                try (PreparedStatement ins = connection.prepareStatement(
                        "INSERT INTO users(id, username, password, full_name, role) VALUES(?,?,?,?,?)")) {
                    ins.setString(1, "admin-001");
                    ins.setString(2, "admin");
                    ins.setString(3, hashPassword("admin123"));
                    ins.setString(4, "Administrator");
                    ins.setString(5, UserRole.ADMIN.name());
                    ins.executeUpdate();
                    System.out.println("[DB] Default admin created: admin / admin123");
                }
            }
        } catch (SQLException e) {
            System.err.println("[DB] Seed failed: " + e.getMessage());
        }
    }


    // PASSWORD HASHING (SHA-256 đơn giản)

    public static String hashPassword(String plain) { // nhận pass dạng thường
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256"); // mã hóá theo kiểu SHA-256
            byte[] hash = md.digest(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            // byte[] hash = md.digest: chuyển thành dạng byte
            var sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            // chuyển byte → hex string
            return sb.toString();
        } catch (Exception e) {
            return plain; // fallback
        }
    }
    // CLOSE
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                System.out.println("[DB] Connection closed.");
            }
        } catch (SQLException e) {
            System.err.println("[DB] Error closing: " + e.getMessage());
        }
    }
}