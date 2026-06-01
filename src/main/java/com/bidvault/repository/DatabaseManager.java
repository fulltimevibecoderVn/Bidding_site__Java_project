package com.bidvault.repository;

import com.bidvault.domain.user.UserRole;

import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

public class DatabaseManager {

    // Quản lý kết nối dùng chung tới MySQL local.
    private static DatabaseManager instance;

    private Connection connection;

    private DatabaseManager() {
        connect();
        initSchema();
        seedDefaultAdmin();
    }

    public static DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    private static Properties loadDbProperties() {
        Properties props = new Properties();

        // Giá trị mặc định giúp app chạy khi thiếu db.properties.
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

            // Kết nối chưa chọn database để có thể tự tạo schema.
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

    public Connection getConnection() {
        try {
            // Tự kết nối lại nếu MySQL ngắt connection.
            if (connection == null || connection.isClosed() || !connection.isValid(2)) {
                System.out.println("[DB] Connection lost — reconnecting...");
                connect();
            }
        } catch (SQLException e) {
            connect();
        }
        return connection;
    }

    private void initSchema() {
        // Tạo schema khi khởi động để setup local đơn giản hơn.
        String[] ddl = {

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

            """
            CREATE TABLE IF NOT EXISTS bids (
                id         VARCHAR(64) NOT NULL PRIMARY KEY,
                auction_id VARCHAR(64) NOT NULL,
                bidder_id  VARCHAR(64) NOT NULL,
                amount     DOUBLE      NOT NULL,
                timestamp  DATETIME    DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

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
