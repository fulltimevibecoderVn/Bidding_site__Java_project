package com.bidvault.repository;

import com.bidvault.domain.user.UserRole;

import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

/**
 * Quản lý kết nối MySQL theo pattern Singleton.
 *
 * <p><b>Singleton Pattern:</b> Chỉ có 1 instance DatabaseManager trong toàn ứng dụng.
 * Mọi Repository (UserRepository, AuctionRepository...) đều gọi
 * {@code DatabaseManager.getInstance().getConnection()} để lấy kết nối chung.</p>
 *
 * <p><b>Cấu hình kết nối:</b> Đọc từ {@code src/main/resources/db.properties}
 * với các khóa: {@code db.host}, {@code db.port}, {@code db.name},
 * {@code db.username}, {@code db.password}. Nếu file không tồn tại,
 * dùng giá trị mặc định (localhost/3306/bidvault/root).</p>
 *
 * <p><b>Schema auto-create:</b> Khi khởi động lần đầu, hệ thống tự tạo 5 bảng:
 * <ul>
 *   <li>{@code users}     — id, username, password, email, full_name, role, is_banned</li>
 *   <li>{@code items}     — id, name, category, start_price, seller_id, description</li>
 *   <li>{@code auctions}  — id, item_id, start_time, end_time, status, current_price, current_winner_id</li>
 *   <li>{@code bids}      — id, auction_id, bidder_id, amount, timestamp</li>
 *   <li>{@code auto_bids} — id, auction_id, bidder_id, max_bid, increment, active</li>
 * </ul>
 * </p>
 *
 * <p><b>Password Hashing:</b> Dùng SHA-256 → chuỗi hex 64 ký tự.
 * Không bao giờ lưu mật khẩu dạng plain text vào DB.</p>
 */
public class DatabaseManager {

    /**
     * Instance duy nhất của Singleton — static nên thuộc về class, không phải object.
     * null khi chưa có ai gọi getInstance().
     */
    private static DatabaseManager instance;

    /** Kết nối JDBC hiện tại tới MySQL. Được tái tạo tự động nếu bị đứt. */
    private Connection connection;

    /**
     * Constructor private — ngăn tạo instance từ bên ngoài (đặc điểm của Singleton).
     * Thực hiện 3 bước: kết nối DB → tạo schema → seed admin mặc định.
     */
    private DatabaseManager() {
        connect();          // [1] Kết nối MySQL, tự tạo database nếu chưa có
        initSchema();       // [2] Tạo 5 bảng nếu chưa có (CREATE TABLE IF NOT EXISTS)
        seedDefaultAdmin(); // [3] Tạo tài khoản admin mặc định nếu bảng users rỗng
    }

    /**
     * Trả về instance duy nhất của {@code DatabaseManager}.
     * Tạo mới nếu chưa tồn tại (lazy initialization).
     *
     * <p><b>Lưu ý:</b> Phiên bản này không dùng double-checked locking —
     * an toàn vì App.java chỉ gọi getInstance() từ JavaFX Application thread khi khởi động.</p>
     *
     * @return instance singleton đã được khởi tạo
     */
    public static DatabaseManager getInstance() {
        if (instance == null) {          // Chưa có instance → tạo mới
            instance = new DatabaseManager();
        }
        return instance; // Trả về instance đã tạo sẵn
    }

    /**
     * Đọc cấu hình kết nối từ {@code db.properties} trong classpath.
     * Nếu file không tồn tại hoặc không đọc được, dùng giá trị mặc định (localhost).
     *
     * @return {@link Properties} chứa toàn bộ cấu hình kết nối DB
     */
    private static Properties loadDbProperties() {
        Properties props = new Properties();

        // Giá trị mặc định — sẽ bị ghi đè nếu db.properties tồn tại
        props.setProperty("db.host",                    "localhost");      // MySQL server host
        props.setProperty("db.port",                    "3306");           // MySQL default port
        props.setProperty("db.name",                    "bidvault");       // Tên database
        props.setProperty("db.username",                "root");           // Username MySQL
        props.setProperty("db.password",                "");               // Password (rỗng = không có pass)
        props.setProperty("db.useSSL",                  "false");          // Không dùng SSL cho local
        props.setProperty("db.allowPublicKeyRetrieval", "true");           // Cần cho MySQL 8+
        props.setProperty("db.serverTimezone",          "Asia/Ho_Chi_Minh"); // Múi giờ Việt Nam
        props.setProperty("db.characterEncoding",       "UTF-8");          // Encoding cho tiếng Việt

        // Thử đọc từ file db.properties trong classpath (src/main/resources/)
        try (InputStream in = DatabaseManager.class.getResourceAsStream("/db.properties")) {
            if (in != null) {
                props.load(in); // Ghi đè các giá trị mặc định bằng giá trị từ file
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
     *   <li>Kết nối vào MySQL server (không chỉ định database) → tạo database nếu chưa có.</li>
     *   <li>Kết nối vào database cụ thể với encoding UTF-8.</li>
     * </ol>
     *
     * <p><b>Tại sao cần 2 bước?</b> JDBC không cho phép kết nối vào database chưa tồn tại.
     * Bước 1 kết nối vào server (URL không có DB name) để chạy CREATE DATABASE.</p>
     *
     * @throws RuntimeException nếu JDBC driver không tìm thấy hoặc không thể kết nối MySQL
     */
    private void connect() {
        Properties cfg = loadDbProperties(); // Đọc cấu hình từ file hoặc dùng mặc định

        // Lấy từng thông số từ Properties
        String host    = cfg.getProperty("db.host");
        String port    = cfg.getProperty("db.port");
        String dbName  = cfg.getProperty("db.name");
        String user    = cfg.getProperty("db.username");
        String pass    = cfg.getProperty("db.password");
        String useSSL  = cfg.getProperty("db.useSSL");
        String pubKey  = cfg.getProperty("db.allowPublicKeyRetrieval");
        String tz      = cfg.getProperty("db.serverTimezone");
        String charset = cfg.getProperty("db.characterEncoding");

        // URL kết nối vào server (không có database name) — dùng để tạo database
        String baseUrl = String.format(
                "jdbc:mysql://%s:%s/?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=%s",
                host, port, useSSL, pubKey, tz);
        try {
            // Load MySQL JDBC driver (cần có mysql-connector-j trong pom.xml)
            Class.forName("com.mysql.cj.jdbc.Driver");

            // Bước 1: Kết nối vào server → tạo database nếu chưa có
            try (Connection base = DriverManager.getConnection(baseUrl, user, pass);
                 Statement  st   = base.createStatement()) {
                // utf8mb4 hỗ trợ tiếng Việt và emoji đầy đủ
                st.execute("CREATE DATABASE IF NOT EXISTS `" + dbName
                        + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
                System.out.println("[DB] Database '" + dbName + "' ensured.");
            }
        } catch (Exception e) {
            // Không throw — bước này chỉ là auto-create, có thể DB đã tồn tại
            System.err.println("[DB] Could not auto-create database: " + e.getMessage());
        }

        // URL kết nối vào database cụ thể — có đầy đủ thông số encoding
        String url = String.format(
                "jdbc:mysql://%s:%s/%s?useSSL=%s&allowPublicKeyRetrieval=%s&serverTimezone=%s&characterEncoding=%s",
                host, port, dbName, useSSL, pubKey, tz, charset);
        try {
            Class.forName("com.mysql.cj.jdbc.Driver"); // Load driver lần 2 (idempotent — an toàn)

            // Bước 2: Kết nối vào database chính
            connection = DriverManager.getConnection(url, user, pass);
            connection.setAutoCommit(true); // Mỗi statement tự commit — không dùng transaction thủ công
            System.out.println("[DB] Connected to MySQL: " + host + ":" + port + "/" + dbName);

        } catch (ClassNotFoundException e) {
            // Driver không có trong classpath → lỗi nghiêm trọng, không thể tiếp tục
            throw new RuntimeException(
                    "[DB] MySQL JDBC driver not found! Kiểm tra dependency mysql-connector-j trong pom.xml", e);
        } catch (SQLException e) {
            // Không kết nối được → kiểm tra MySQL có đang chạy không
            throw new RuntimeException(
                    "[DB] Cannot connect to MySQL: " + e.getMessage()
                    + "\n     Kiem tra MySQL dang chay va cau hinh trong db.properties", e);
        }
    }

    /**
     * Trả về kết nối JDBC hiện tại.
     *
     * <p>Nếu kết nối đã đóng hoặc không phản hồi trong 2 giây → tự động kết nối lại.
     * Điều này xử lý trường hợp MySQL server restart hoặc connection timeout sau thời gian dài idle.</p>
     *
     * @return {@link Connection} đang hoạt động
     */
    public Connection getConnection() {
        try {
            // Kiểm tra kết nối: null, đã đóng, hoặc không phản hồi trong 2 giây
            if (connection == null || connection.isClosed() || !connection.isValid(2)) {
                System.out.println("[DB] Connection lost — reconnecting...");
                connect(); // Tái kết nối tự động
            }
        } catch (SQLException e) {
            connect(); // Nếu kiểm tra isValid() throw exception → cũng reconnect
        }
        return connection; // Trả về kết nối đang hoạt động
    }

    /**
     * Khởi tạo toàn bộ schema bằng các câu lệnh {@code CREATE TABLE IF NOT EXISTS}.
     * Được gọi một lần trong constructor ngay sau khi kết nối thành công.
     * Idempotent: an toàn khi gọi nhiều lần (IF NOT EXISTS).
     *
     * @throws RuntimeException nếu có lỗi SQL khi tạo bảng
     */
    private void initSchema() {
        // Mảng DDL — tạo 5 bảng theo thứ tự phụ thuộc
        String[] ddl = {

            // Bảng users: lưu thông tin người dùng (Bidder, Seller, Admin)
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

            // Bảng items: lưu thông tin sản phẩm (Electronics, Art, Vehicle)
            // Thông tin đặc thù của từng loại lưu trong cột description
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

            // Bảng auctions: lưu thông tin phiên đấu giá
            // current_price được cập nhật mỗi khi có bid mới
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

            // Bảng bids: lưu lịch sử tất cả lần đặt giá hợp lệ
            """
            CREATE TABLE IF NOT EXISTS bids (
                id         VARCHAR(64) NOT NULL PRIMARY KEY,
                auction_id VARCHAR(64) NOT NULL,
                bidder_id  VARCHAR(64) NOT NULL,
                amount     DOUBLE      NOT NULL,
                timestamp  DATETIME    DEFAULT NOW()
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """,

            // Bảng auto_bids: lưu cấu hình đặt giá tự động của Bidder
            // UNIQUE KEY (auction_id, bidder_id): mỗi Bidder chỉ có 1 auto-bid/phiên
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

        // Thực thi từng DDL statement
        try (Statement st = connection.createStatement()) {
            for (String sql : ddl) {
                st.execute(sql); // IF NOT EXISTS đảm bảo idempotent
            }
            System.out.println("[DB] Schema initialized.");
        } catch (SQLException e) {
            throw new RuntimeException("[DB] Schema init failed: " + e.getMessage(), e);
        }
    }

    /**
     * Tạo tài khoản admin mặc định ({@code admin}/{@code admin123}) nếu bảng users còn rỗng.
     * Mật khẩu được hash SHA-256 trước khi lưu vào DB — không bao giờ lưu plain text.
     */
    private void seedDefaultAdmin() {
        // Đếm số lượng user — nếu 0 thì tạo admin mặc định
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM users")) {
            ResultSet rs = ps.executeQuery();
            if (rs.next() && rs.getInt(1) == 0) { // Bảng rỗng → tạo admin
                try (PreparedStatement ins = connection.prepareStatement(
                        "INSERT INTO users(id, username, password, full_name, role) VALUES(?,?,?,?,?)")) {
                    ins.setString(1, "admin-001");                  // ID cố định cho admin mặc định
                    ins.setString(2, "admin");                      // Username: admin
                    ins.setString(3, hashPassword("admin123"));     // Hash password: admin123
                    ins.setString(4, "Administrator");              // Họ tên hiển thị
                    ins.setString(5, UserRole.ADMIN.name());        // Role: ADMIN
                    ins.executeUpdate();
                    System.out.println("[DB] Default admin created: admin / admin123");
                }
            }
        } catch (SQLException e) {
            System.err.println("[DB] Seed failed: " + e.getMessage());
        }
    }

    /**
     * Băm mật khẩu bằng thuật toán SHA-256, trả về chuỗi hex 64 ký tự.
     *
     * <p><b>Ví dụ:</b> "admin123" → "240be518..." (64 ký tự hex)</p>
     * <p><b>An toàn:</b> SHA-256 là hàm một chiều — không thể đảo ngược về plain text.</p>
     *
     * @param plain mật khẩu gốc (plain text)
     * @return chuỗi hex SHA-256 64 ký tự, hoặc plain text nếu thuật toán không khả dụng
     */
    public static String hashPassword(String plain) {
        try {
            // Lấy instance của MessageDigest cho SHA-256
            var md = java.security.MessageDigest.getInstance("SHA-256");

            // Chuyển plain text thành bytes UTF-8, rồi tính hash
            byte[] hash = md.digest(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            // Chuyển mảng byte thành chuỗi hex (mỗi byte → 2 ký tự hex)
            var sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b)); // %02x: hex 2 chữ số, chữ thường
            return sb.toString(); // 32 bytes × 2 = 64 ký tự hex

        } catch (Exception e) {
            // SHA-256 có sẵn trong mọi JVM chuẩn — exception này gần như không xảy ra
            return plain; // Fallback: trả về plain text (không hash được)
        }
    }

    /**
     * Đóng kết nối JDBC nếu đang mở.
     * Nên gọi khi ứng dụng tắt (App.stop()) để giải phóng connection pool MySQL.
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
