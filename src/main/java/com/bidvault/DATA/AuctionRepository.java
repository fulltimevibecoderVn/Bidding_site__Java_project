package com.bidvault.DATA;

import com.bidvault.AUCTION_CORE.Auction;
import com.bidvault.AUCTION_CORE.AuctionStatus;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Xử lý toàn bộ thao tác CRUD với bảng {@code auctions} và {@code bids} trong MySQL.
 *
 * <p>Cung cấp các phương thức truy vấn, lưu, cập nhật, xóa phiên đấu giá và
 * lịch sử đặt giá; đồng thời chuyển đổi {@link ResultSet} thành domain object
 * {@link Auction} để tầng service sử dụng.</p>
 */
public class AuctionRepository {

    /** Định dạng datetime dùng khi đọc/ghi cột DATETIME trong MySQL. */
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Kết nối JDBC tới database. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public AuctionRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lấy toàn bộ phiên đấu giá, sắp xếp theo thời gian tạo mới nhất trước.
     *
     * @return danh sách tất cả phiên đấu giá
     */
    public List<Auction> findAll() {
        List<Auction> list = new ArrayList<>();
        String sql = "SELECT * FROM auctions ORDER BY created_at DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findAll error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Lấy các phiên đang hoạt động (trạng thái RUNNING hoặc OPEN),
     * sắp xếp theo {@code end_time} tăng dần (phiên sắp hết hạn được ưu tiên trước).
     *
     * @return danh sách phiên đang hoạt động
     */
    public List<Auction> findActive() {
        List<Auction> list = new ArrayList<>();
        String sql = "SELECT * FROM auctions WHERE status IN ('RUNNING','OPEN') ORDER BY end_time ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findActive error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Tìm một phiên đấu giá theo ID.
     *
     * @param id ID của phiên cần tìm
     * @return domain object {@link Auction}, hoặc {@code null} nếu không tồn tại
     */
    public Auction findById(String id) {
        String sql = "SELECT * FROM auctions WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs);
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findById error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Tìm phiên đấu giá theo {@code item_id}.
     *
     * @param itemId ID của sản phẩm
     * @return domain object {@link Auction}, hoặc {@code null} nếu item chưa có phiên nào
     */
    public Auction findByItemId(String itemId) {
        String sql = "SELECT * FROM auctions WHERE item_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, itemId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs);
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findByItemId error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Chèn một phiên đấu giá mới vào bảng {@code auctions}.
     *
     * @param auction domain object cần lưu
     * @return chính object đầu vào nếu thành công, {@code null} nếu lỗi DB
     */
    public Auction save(Auction auction) {
        String sql = """
            INSERT INTO auctions(id, item_id, start_time, end_time, status, current_price)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auction.getId());
            ps.setString(2, auction.getItemId());
            ps.setString(3, auction.getStartTime() != null
                    ? auction.getStartTime().format(FMT) : null);
            ps.setString(4, auction.getEndTime() != null
                    ? auction.getEndTime().format(FMT) : null);
            ps.setString(5, auction.getStatus().name());
            ps.setDouble(6, auction.getCurrentPrice());
            ps.executeUpdate();
            System.out.println("[AuctionRepo] Saved auction: " + auction.getId());
            return auction;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] save error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Cập nhật trạng thái, giá hiện tại, thời gian kết thúc và người thắng hiện tại của phiên.
     * Được gọi sau mỗi lần đặt giá thành công hoặc thay đổi trạng thái phiên.
     *
     * @param auction domain object chứa dữ liệu cần cập nhật
     * @return {@code true} nếu cập nhật thành công ít nhất 1 hàng
     */
    public boolean update(Auction auction) {
        String sql = """
            UPDATE auctions
            SET status = ?, current_price = ?, end_time = ?, current_winner_id = ?
            WHERE id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auction.getStatus().name());
            ps.setDouble(2, auction.getCurrentPrice());
            ps.setString(3, auction.getEndTime() != null
                    ? auction.getEndTime().format(FMT) : null);
            ps.setString(4, auction.getCurrentWinnerId());
            ps.setString(5, auction.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] update error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Xóa phiên đấu giá và toàn bộ bids liên quan.
     * Thứ tự xóa: xóa bids trước, sau đó xóa auction để tuân thủ ràng buộc khóa ngoại.
     *
     * @param auctionId ID phiên cần xóa
     * @return {@code true} nếu xóa phiên thành công
     */
    public boolean delete(String auctionId) {
        try {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM bids WHERE auction_id = ?")) {
                ps.setString(1, auctionId);
                int bids = ps.executeUpdate();
                System.out.println("[AuctionRepo] Deleted " + bids + " bids for: " + auctionId);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM auctions WHERE id = ?")) {
                ps.setString(1, auctionId);
                int rows = ps.executeUpdate();
                System.out.println("[AuctionRepo] Deleted auction: " + auctionId);
                return rows > 0;
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] delete error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Cập nhật riêng trường {@code end_time} của một phiên.
     * Dùng khi Admin gia hạn phiên đấu giá.
     *
     * @param auctionId  ID phiên cần cập nhật
     * @param newEndTime Thời gian kết thúc mới
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean updateEndTime(String auctionId, java.time.LocalDateTime newEndTime) {
        String sql = "UPDATE auctions SET end_time = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newEndTime.format(FMT));
            ps.setString(2, auctionId);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] Updated endTime: " + auctionId + " → " + newEndTime);
            return rows > 0;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] updateEndTime error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Đọc {@code start_time} của một phiên đấu giá trực tiếp từ DB.
     *
     * @param auctionId ID phiên cần đọc
     * @return {@link LocalDateTime} hoặc {@code null} nếu chưa có / không tồn tại
     */
    public LocalDateTime getStartTime(String auctionId) {
        String sql = "SELECT start_time FROM auctions WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                String raw = rs.getString("start_time");
                return raw != null ? LocalDateTime.parse(raw, FMT) : null;
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] getStartTime error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Cập nhật riêng trường {@code start_time} của một phiên.
     * Dùng khi Seller thay đổi thời gian bắt đầu phiên chưa chạy (OPEN).
     *
     * @param auctionId    ID phiên cần cập nhật
     * @param newStartTime Thời gian bắt đầu mới
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean updateStartTime(String auctionId, LocalDateTime newStartTime) {
        String sql = "UPDATE auctions SET start_time = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStartTime.format(FMT));
            ps.setString(2, auctionId);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] Updated startTime: " + auctionId + " → " + newStartTime);
            return rows > 0;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] updateStartTime error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Xóa toàn bộ lịch sử đặt giá của một bidder trong bảng {@code bids}.
     * Dùng khi Admin xóa tài khoản bidder.
     *
     * @param bidderId ID của bidder cần xóa lịch sử
     * @return {@code true} nếu thao tác không gặp lỗi DB
     */
    public boolean clearBidHistory(String bidderId) {
        String sql = "DELETE FROM bids WHERE bidder_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, bidderId);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] Xóa " + rows + " bids của: " + bidderId);
            return true;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] clearBidHistory error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Lấy tất cả lượt đặt giá trong các phiên thuộc về một seller.
     * Sử dụng JOIN qua {@code auctions → items} để lọc theo {@code seller_id};
     * kèm theo tên bidder từ bảng {@code users}.
     *
     * @param sellerId ID của seller
     * @return danh sách {@link BidRecord} của seller
     */
    public List<BidRecord> findBidsBySeller(String sellerId) {
        List<BidRecord> list = new ArrayList<>();
        String sql = """
            SELECT b.auction_id, i.name as item_name, i.category,
                   b.amount, a.current_price, a.status, b.timestamp,
                   u.username as bidder_name
            FROM bids b
            JOIN auctions a ON b.auction_id = a.id
            JOIN items    i ON a.item_id    = i.id
            LEFT JOIN users u ON b.bidder_id = u.id
            WHERE i.seller_id = ?
            ORDER BY b.timestamp DESC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sellerId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                String bidderName = rs.getString("bidder_name");
                if (bidderName == null) bidderName = "Ẩn danh";
                list.add(new BidRecord(
                        rs.getString("auction_id"),
                        rs.getString("item_name") + " (" + bidderName + ")",
                        rs.getString("category"),
                        rs.getDouble("amount"),
                        rs.getDouble("current_price"),
                        rs.getString("status"),
                        rs.getString("timestamp")
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findBidsBySeller error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Xóa toàn bộ bids thuộc các phiên của một seller.
     * Sử dụng subquery: {@code DELETE bids WHERE auction_id IN (auctions của seller)}.
     * Dùng khi Admin xóa tài khoản seller.
     *
     * @param sellerId ID của seller
     * @return {@code true} nếu thao tác không gặp lỗi DB
     */
    public boolean clearBidHistoryForSeller(String sellerId) {
        String sql = """
            DELETE FROM bids
            WHERE auction_id IN (
                SELECT a.id FROM auctions a
                JOIN items i ON a.item_id = i.id
                WHERE i.seller_id = ?
            )
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sellerId);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] Xóa " + rows + " bids của seller: " + sellerId);
            return true;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] clearBidHistoryForSeller error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Ghi nhận một lượt đặt giá: chèn bản ghi vào bảng {@code bids},
     * đồng thời cập nhật {@code current_price} trong bảng {@code auctions}
     * và xác nhận lại từ DB để đảm bảo tính nhất quán.
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    Số tiền đặt giá
     * @return {@code true} nếu ghi thành công
     */
    public boolean saveBid(String auctionId, String bidderId, double amount) {
        String bidId = java.util.UUID.randomUUID().toString();
        System.out.println("[AuctionRepo] saveBid — auctionId=" + auctionId
                + " amount=" + amount);

        String sql = "INSERT INTO bids(id, auction_id, bidder_id, amount) VALUES(?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, bidId);
            ps.setString(2, auctionId);
            ps.setString(3, bidderId);
            ps.setDouble(4, amount);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] bids INSERT rows=" + rows);

            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE auctions SET current_price = ? WHERE id = ?")) {
                upd.setDouble(1, amount);
                upd.setString(2, auctionId);
                int upRows = upd.executeUpdate();
                System.out.println("[AuctionRepo] auctions UPDATE rows=" + upRows
                        + " current_price=" + amount);

                // Đọc lại để xác nhận current_price đã được ghi đúng vào DB
                try (PreparedStatement check = conn.prepareStatement(
                        "SELECT current_price FROM auctions WHERE id = ?")) {
                    check.setString(1, auctionId);
                    ResultSet rs = check.executeQuery();
                    if (rs.next()) {
                        System.out.println("[AuctionRepo] VERIFY current_price in DB = "
                                + rs.getDouble("current_price"));
                    }
                }
            }
            return true;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] saveBid ERROR: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Lấy toàn bộ lịch sử đặt giá của một phiên, join với bảng {@code users}
     * để lấy tên hiển thị; sắp xếp theo {@code amount} giảm dần (giá cao nhất lên đầu).
     *
     * @param auctionId ID phiên cần truy vấn
     * @return danh sách {@link BidHistoryEntry}
     */
    public List<BidHistoryEntry> findBidsByAuction(String auctionId) {
        List<BidHistoryEntry> list = new ArrayList<>();
        String sql = """
            SELECT b.bidder_id, b.amount, b.timestamp,
                   u.username, u.full_name
            FROM bids b
            LEFT JOIN users u ON b.bidder_id = u.id
            WHERE b.auction_id = ?
            ORDER BY b.amount DESC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                String username  = rs.getString("username");
                String fullName  = rs.getString("full_name");
                String display   = (fullName != null && !fullName.isBlank()) ? fullName : username;
                list.add(new BidHistoryEntry(
                        display != null ? display : "Ẩn danh",
                        rs.getDouble("amount"),
                        rs.getString("timestamp")
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findBidsByAuction error: " + e.getMessage());
        }
        return list;
    }

    /**
     * DTO đại diện cho một lượt đặt giá trong lịch sử phiên, dùng để hiển thị trên UI.
     */
    public static class BidHistoryEntry {
        /** Tên hiển thị của người đặt giá (fullName ưu tiên, fallback về username). */
        public final String username;
        /** Số tiền đã đặt. */
        public final double amount;
        /** Timestamp của lượt đặt giá (định dạng "yyyy-MM-dd HH:mm:ss"). */
        public final String timestamp;

        /**
         * Tạo một entry lịch sử đặt giá.
         *
         * @param username  tên hiển thị người đặt giá
         * @param amount    số tiền đặt
         * @param timestamp thời điểm đặt giá
         */
        public BidHistoryEntry(String username, double amount, String timestamp) {
            this.username  = username;
            this.amount    = amount;
            this.timestamp = timestamp;
        }

        /**
         * Trích phần giờ:phút từ timestamp DB (định dạng "yyyy-MM-dd HH:mm:ss").
         * Ví dụ: {@code "2024-01-15 14:32:00"} → {@code "14:32"}.
         *
         * @return chuỗi giờ:phút, hoặc {@code "—"} nếu timestamp null/lỗi
         */
        public String formatTime() {
            if (timestamp == null) return "—";
            try {
                return timestamp.substring(11, 16);
            } catch (Exception e) { return "—"; }
        }

        /**
         * Tạo chữ viết tắt từ tên người dùng.
         * Ví dụ: {@code "Nguyen Van A"} → {@code "NA"}.
         *
         * @return chuỗi viết tắt 1–2 ký tự in hoa
         */
        public String initials() {
            if (username == null || username.isBlank()) return "?";
            String[] parts = username.trim().split("\\s+");
            if (parts.length >= 2)
                return ("" + parts[0].charAt(0) + parts[parts.length-1].charAt(0)).toUpperCase();
            return username.substring(0, Math.min(2, username.length())).toUpperCase();
        }
    }

    /**
     * Lấy toàn bộ lịch sử đặt giá của một bidder, join với {@code auctions} và {@code items}
     * để lấy tên sản phẩm, danh mục, giá hiện tại và trạng thái phiên.
     * Dùng cho màn hình MyBids và Dashboard.
     *
     * @param bidderId ID của bidder cần truy vấn
     * @return danh sách {@link BidRecord} sắp xếp theo thời gian giảm dần
     */
    public List<BidRecord> findBidsByUser(String bidderId) {
        List<BidRecord> list = new ArrayList<>();
        String sql = """
            SELECT b.id, b.auction_id, b.amount, b.timestamp,
                   a.status, a.current_price, i.name as item_name, i.category
            FROM bids b
            JOIN auctions a ON b.auction_id = a.id
            JOIN items i    ON a.item_id    = i.id
            WHERE b.bidder_id = ?
            ORDER BY b.timestamp DESC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, bidderId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new BidRecord(
                        rs.getString("auction_id"),
                        rs.getString("item_name"),
                        rs.getString("category"),
                        rs.getDouble("amount"),
                        rs.getDouble("current_price"),
                        rs.getString("status"),
                        rs.getString("timestamp")
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findBidsByUser error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành domain object {@link Auction}.
     * Tái tạo trạng thái bằng cách gọi các phương thức transition (start/finish/cancel)
     * vì {@link Auction} không có setter cho status; đồng thời khôi phục
     * {@code currentWinnerId} từ DB.
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return domain object {@link Auction} tương ứng
     * @throws SQLException nếu có lỗi đọc dữ liệu từ ResultSet
     */
    private Auction mapRow(ResultSet rs) throws SQLException {
        String id           = rs.getString("id");
        String itemId       = rs.getString("item_id");
        double currentPrice = rs.getDouble("current_price");
        String statusStr    = rs.getString("status");
        String endTimeStr   = rs.getString("end_time");

        LocalDateTime endTime = endTimeStr != null
                ? LocalDateTime.parse(endTimeStr, FMT)
                : LocalDateTime.now().plusDays(1);

        AuctionStatus status = AuctionStatus.OPEN;
        try { status = AuctionStatus.valueOf(statusStr); } catch (Exception ignored) {}

        Auction auction = new Auction(id, itemId, currentPrice, endTime);

        // Tái tạo trạng thái domain object bằng các phương thức transition
        if (status == AuctionStatus.RUNNING) auction.start();
        else if (status == AuctionStatus.FINISHED) { auction.start(); auction.finish(); }
        else if (status == AuctionStatus.CANCELED) auction.cancel();

        // Khôi phục currentWinnerId — cần thiết để auto-bid engine biết ai đang dẫn đầu
        try {
            String winnerId = rs.getString("current_winner_id");
            if (winnerId != null && !winnerId.isBlank()) {
                auction.setCurrentWinnerId(winnerId);
            }
        } catch (Exception ignored) {} // cột có thể chưa tồn tại trong schema cũ

        return auction;
    }

    /**
     * DTO tổng hợp thông tin một lượt đặt giá kèm thông tin phiên và sản phẩm, dùng cho UI.
     */
    public static class BidRecord {
        /** ID phiên đấu giá. */
        public final String auctionId;
        /** Tên sản phẩm. */
        public final String itemName;
        /** Danh mục sản phẩm. */
        public final String category;
        /** Trạng thái phiên (RUNNING, FINISHED, v.v.). */
        public final String status;
        /** Thời điểm đặt giá. */
        public final String timestamp;
        /** Giá người dùng đã đặt. */
        public final double myBid;
        /** Giá hiện tại cao nhất trong phiên. */
        public final double currentPrice;

        /**
         * Tạo một bản ghi đặt giá.
         *
         * @param auctionId    ID phiên
         * @param itemName     tên sản phẩm
         * @param category     danh mục
         * @param myBid        giá người dùng đặt
         * @param currentPrice giá cao nhất hiện tại
         * @param status       trạng thái phiên
         * @param timestamp    thời điểm đặt giá
         */
        public BidRecord(String auctionId, String itemName, String category,
                         double myBid, double currentPrice,
                         String status, String timestamp) {
            this.auctionId    = auctionId;
            this.itemName     = itemName;
            this.category     = category;
            this.myBid        = myBid;
            this.currentPrice = currentPrice;
            this.status       = status;
            this.timestamp    = timestamp;
        }

        /**
         * Kiểm tra user có đang dẫn đầu không.
         * Điều kiện: giá đặt bằng giá hiện tại cao nhất VÀ phiên đang RUNNING.
         *
         * @return {@code true} nếu user đang dẫn đầu
         */
        public boolean isLeading() {
            return myBid >= currentPrice && "RUNNING".equals(status);
        }
    }
}
