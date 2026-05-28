package com.bidvault.repository;

import com.bidvault.domain.user.UserRole;

import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

/**
 * Quản lý kết nối MySQL theo pattern Singleton.
 *
 * <p>Cấu hình kết nối được đọc từ {@code src/main/resources/db.properties}
 * với các khóa: {@code db.host}, {@code db.port}, {@code db.name},
 * {@code db.username}, {@code db.password}. Nếu file không tồn tại,
 * các giá trị mặc định (localhost/3306/bidvault/root) được sử dụng.</p>
 *
 * <p>Schema các bảng được khởi tạo tự động khi lần đầu kết nối:
 * <ul>
 *   <li>{@code users}     — id, username, password, email, full_name, role, is_banned</li>
 *   <li>{@code items}     — id, name, category, start_price, seller_id, description</li>
 *   <li>{@code auctions}  — id, item_id, start_time, end_time, status, current_price, current_winner_id</li>
 *   <li>{@code bids}      — id, auction_id, bidder_id, amount, timestamp</li>
 *   <li>{@code auto_bids} — id, auction_id, bidder_id, max_bid, increment, active</li>
 * </ul>
 * </p>
 */
public class DatabaseManager {

    /** Instance duy nhất của Singleton. */
    private static DatabaseManager instance;

    /** Kết nối JDBC hiện tại tới MySQL. */
    private Connection connection;

    /** Khởi tạo kết nối, tạo schema và seed dữ liệu admin mặc định. */
    private DatabaseManager() {
        connect();
        initSchema();
        seedDefaultAdmin();
    }

    /**
     * Trả về instance duy nhất của {@code DatabaseManager}.
     * Tạo mới nếu chưa tồn tại.
     *
     * @return instance singleton
     */
    public static DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    /**
     * Đọc cấu hình kết nối từ {@code db.properties} trong classpath.
     * Nếu file không tồn tại hoặc không đọc được, trả về giá trị mặc định.
     *
     * @return {@link Properties} chứa toàn bộ cấu hình kết nối
     */
    private static Properties loadDbProperties() {
        Properties props = new Properties();
        props.setProperty("db.host",                    "localhost");
        props.setProperty("db.port",                    "3306");
        props.setProperty("db.name",                    "bidvault");
        props.setProperty("db.username",                "root");
        props.setProperty("db.password",                "");
        props.setProperty("db.useSSL",                  "false");
        props.setProperty("db.allowPublicKeyRetrieval", "true");
        props.setProperty("db.serverTimezone",          "Asia/Ho_Chi_Minh");
        props.setProperty("db.characterEncoding",       "UTF-8");

        try (InputStream in = DatabaseManager.class.getResourceAsStream("/db.properties")) {
            if (in != null) {
                props.load(in);
            } else {
                System.err.println("[DB] db.properties not found — using defaults");
            }
        } catch (Exception e) {
            System.err.println("[DB] Cannot load db.properties: " + e.getMessage());
        }
        return props;
    }

    /**
     * Thiết lập kết nối MySQL theo hai bước:
     * <ol>
     *   <li>Tạo database nếu chưa tồn tại bằng cách kết nối vào server (không chỉ định DB).</li>
     *   <li>Kết nối vào database chính với encoding UTF-8.</li>
     * </ol>
     *
     * @throws RuntimeException nếu driver JDBC không tìm thấy hoặc không thể kết nối
     */
    private void connect() {
        Properties cfg = loadDbProperties();

        String host    = cfg.getProperty("db.host");
        String port    = cfg.getProperty("db.port");
        String dbName  = cfg.getProperty("db.name");
        String user    = cfg.getProperty("db.username");
        String pass    = cfg.getProperty("db.password");
        String useSSL  = cfg.getProperty("db.useSSL");
        String pubKey  = cfg.getProperty("db.allowPublicKeyRetrieval");
        String tz      = cfg.getProperty("db.serverTimezone");
        String charset = cfg.getProperty("db.characterEncoding");

        String baseUrl = String.format(
                "jdbc:mysql://%s:%s/?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=%s",
                host, port, useSSL, pubKey, tz);
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            try (Connection base = DriverManager.getConnection(baseUrl, user, pass);
                 Statement  st   = base.createStatement()) {
                st.execute("CREATE DATABASE IF NOT EXISTS `" + dbName
                        + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
                System.out.println("[DB] Database '" + dbName + "' ensured.");
            }
        } catch (Exception e) {
            System.err.println("[DB] Could not auto-create database: " + e.getMessage());
        }

        String url = String.format(
                "jdbc:mysql://%s:%s/%s?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=%s&characterEncoding=%s",
                host, port, dbName, useSSL, pubKey, tz, charset);
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            connection = DriverManager.getConnection(url, user, pass);
            connection.setAutoCommit(true);
            System.out.println("[DB] Connected to MySQL: " + host + ":" + port + "/" + dbName);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(
                    "[DB] MySQL JDBC driver not found! Kiểm tra dependency mysql-connector-j trong pom.xml", e);
        } catch (SQLException e) {
            throw new RuntimeException(
                    "[DB] Cannot connect to MySQL: " + e.getMessage()
                    + "\n     Kiem tra MySQL dang chay va cau hinh trong db.properties", e);
        }
    }

    /**
     * Trả về kết nối JDBC hiện tại.
     * Nếu kết nối đã đóng hoặc không hợp lệ, tự động kết nối lại trước khi trả về.
     *
     * @return {@link Connection} đang hoạt động
     */
    public Connection getConnection() {
        try {
            if (connection == null || connection.isClosed() || !connection.isValid(2)) {
                System.out.println("[DB] Connection lost — reconnecting...");
                connect();
            }
        } catch (SQLException e) {
            connect();
        }
        return connection;
    }

    /**
     * Khởi tạo toàn bộ schema bằng các câu lệnh {@code CREATE TABLE IF NOT EXISTS}.
     * Được gọi một lần trong constructor ngay sau khi kết nối thành công.
     *
     * @throws RuntimeException nếu có lỗi SQL khi tạo bảng
     */
    private void initSchema() {
        String[] ddl = {

            // users
            """
            CREATE TABLE IF NOT EXISTS users (
                id         VARCHAR(64)  NOT NULL PRIMARY KEY,
                username   VARCHAR(100) NOT NULL UNIQUE,
                password   VARCHAR(255) NOT NULL,
                email      VARCHAR(255),
                full_name  VARCHAR(255),
                role       VARCHAR(20)  NOT NULL DEFAULT 'BIDDER',
                is_banned  TINYINT(1)   NOT NULL DEFAULT 0,
                created_at DATETIME     DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

            // items
            """
            CREATE TABLE IF NOT EXISTS items (
                id          VARCHAR(64)   NOT NULL PRIMARY KEY,
                name        VARCHAR(255)  NOT NULL,
                category    VARCHAR(50),
                start_price DOUBLE        NOT NULL DEFAULT 0,
                seller_id   VARCHAR(64),
                description TEXT,
                created_at  DATETIME      DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

            // auctions
            """
            CREATE TABLE IF NOT EXISTS auctions (
                id                VARCHAR(64) NOT NULL PRIMARY KEY,
                item_id           VARCHAR(64) NOT NULL,
                start_time        DATETIME,
                end_time          DATETIME,
                status            VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                current_price     DOUBLE      NOT NULL DEFAULT 0,
                current_winner_id VARCHAR(64),
                created_at        DATETIME    DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

            // bids
            """
            CREATE TABLE IF NOT EXISTS bids (
                id         VARCHAR(64) NOT NULL PRIMARY KEY,
                auction_id VARCHAR(64) NOT NULL,
                bidder_id  VARCHAR(64) NOT NULL,
                amount     DOUBLE      NOT NULL,
                timestamp  DATETIME    DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

            // auto_bids
            """
            CREATE TABLE IF NOT EXISTS auto_bids (
                id         VARCHAR(64) NOT NULL PRIMARY KEY,
                auction_id VARCHAR(64) NOT NULL,
                bidder_id  VARCHAR(64) NOT NULL,
                max_bid    DOUBLE      NOT NULL,
                increment  DOUBLE      NOT NULL,
                active     TINYINT(1)  NOT NULL DEFAULT 1,
                created_at DATETIME    DEFAULT NOW(),
                UNIQUE KEY uq_auto_bid (auction_id, bidder_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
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

    /**
     * Tạo tài khoản admin mặc định ({@code admin}/{@code admin123}) nếu bảng users còn rỗng.
     * Mật khẩu được hash SHA-256 trước khi lưu vào DB.
     */
    private void seedDefaultAdmin() {
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM users")) {
            ResultSet rs = ps.executeQuery();
            if (rs.next() && rs.getInt(1) == 0) {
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

    /**
     * Băm mật khẩu bằng thuật toán SHA-256 và trả về chuỗi hex 64 ký tự.
     * Nếu thuật toán không khả dụng (không xảy ra trên JVM chuẩn), trả về plain text.
     *
     * @param plain mật khẩu gốc (plain text)
     * @return chuỗi hex SHA-256, hoặc plain text nếu có lỗi
     */
    public static String hashPassword(String plain) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return plain;
        }
    }

    /**
     * Đóng kết nối JDBC nếu đang mở.
     * Nên gọi khi ứng dụng tắt để giải phóng tài nguyên.
     */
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
