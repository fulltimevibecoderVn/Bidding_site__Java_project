package com.bidvault.repository;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Xử lý toàn bộ thao tác CRUD với bảng {@code auctions} và {@code bids} trong MySQL.
 *
 * <p><b>Repository Pattern:</b> Tầng trung gian giữa domain Auction và database.
 * AuctionService gọi AuctionRepository thay vì viết SQL trực tiếp.</p>
 *
 * <p><b>Chức năng chính:</b>
 * <ul>
 *   <li>CRUD phiên đấu giá (findAll, findById, save, update, delete)</li>
 *   <li>Lưu lịch sử bid (saveBid) + cập nhật current_price đồng thời</li>
 *   <li>Truy vấn lịch sử bid theo phiên (findBidsByAuction) và theo user (findBidsByUser)</li>
 *   <li>Chuyển đổi ResultSet → domain Auction (mapRow)</li>
 * </ul>
 * </p>
 *
 * <p><b>Inner classes:</b>
 * {@link BidHistoryEntry} và {@link BidRecord} là DTOs nội bộ để trả về dữ liệu UI.</p>
 */
public class AuctionRepository {

    /**
     * Định dạng datetime dùng khi đọc/ghi cột DATETIME trong MySQL.
     * MySQL lưu "2024-01-15 14:30:00" — cần format này để parse sang LocalDateTime.
     */
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Kết nối JDBC tới database — lấy từ DatabaseManager Singleton. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public AuctionRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lấy toàn bộ phiên đấu giá, sắp xếp theo thời gian tạo mới nhất trước.
     * Dùng bởi AdminAuctionsController và DashboardBidderController.
     *
     * @return danh sách tất cả phiên đấu giá (rỗng nếu có lỗi)
     */
    public List<Auction> findAll() {
        List<Auction> list = new ArrayList<>();
        String sql = "SELECT * FROM auctions ORDER BY created_at DESC"; // Mới nhất lên đầu
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs)); // Mỗi row → 1 Auction domain object
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findAll error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Lấy các phiên đang hoạt động (trạng thái RUNNING hoặc OPEN).
     * Dùng bởi AuctionScheduler.tick() để kiểm tra phiên nào cần đóng.
     * Sắp xếp theo end_time ASC: phiên sắp hết hạn lên đầu.
     *
     * @return danh sách phiên RUNNING hoặc OPEN
     */
    public List<Auction> findActive() {
        List<Auction> list = new ArrayList<>();
        // Chỉ lấy RUNNING và OPEN — bỏ qua FINISHED, PAID, CANCELED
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
     * Dùng bởi AuctionService.getAuctionById(), ClientHandler.handleGetAuctionDetails().
     *
     * @param id ID (UUID) của phiên cần tìm
     * @return domain object {@link Auction}, hoặc {@code null} nếu không tồn tại
     */
    public Auction findById(String id) {
        String sql = "SELECT * FROM auctions WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs); // Có kết quả → chuyển thành Auction
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findById error: " + e.getMessage());
        }
        return null; // Không tìm thấy
    }

    /**
     * Tìm phiên đấu giá theo {@code item_id}.
     * Dùng khi cần biết item đã có phiên đấu giá chưa (Seller xem item của mình).
     *
     * @param itemId ID của sản phẩm
     * @return domain object {@link Auction}, hoặc {@code null} nếu chưa có phiên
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
     * Được gọi sau khi AuctionService.createAuction() đã tạo domain Auction object.
     *
     * @param auction domain object cần lưu — phải có id, itemId, endTime, status, currentPrice
     * @return chính object đầu vào nếu thành công, {@code null} nếu lỗi DB
     */
    public Auction save(Auction auction) {
        String sql = """
            INSERT INTO auctions(id, item_id, start_time, end_time, status, current_price)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auction.getId());        // UUID của phiên
            ps.setString(2, auction.getItemId());    // Sản phẩm đang đấu giá
            // Format startTime thành string MySQL — null nếu chưa bắt đầu
            ps.setString(3, auction.getStartTime() != null
                    ? auction.getStartTime().format(FMT) : null);
            // Format endTime thành string MySQL
            ps.setString(4, auction.getEndTime() != null
                    ? auction.getEndTime().format(FMT) : null);
            ps.setString(5, auction.getStatus().name()); // "OPEN", "RUNNING"...
            ps.setDouble(6, auction.getCurrentPrice());  // Giá hiện tại = giá khởi điểm lúc tạo
            ps.executeUpdate();
            System.out.println("[AuctionRepo] Saved auction: " + auction.getId());
            return auction; // Trả lại chính object đầu vào
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] save error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Cập nhật status, currentPrice, endTime và currentWinnerId của phiên.
     * Được gọi sau mỗi lần bid thành công và khi finish/cancel phiên.
     *
     * @param auction domain object chứa dữ liệu mới nhất cần lưu
     * @return {@code true} nếu UPDATE thành công (ít nhất 1 row)
     */
    public boolean update(Auction auction) {
        String sql = """
            UPDATE auctions
            SET status = ?, current_price = ?, end_time = ?, current_winner_id = ?
            WHERE id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auction.getStatus().name());    // Trạng thái mới
            ps.setDouble(2, auction.getCurrentPrice());     // Giá cao nhất mới
            // endTime có thể đã bị gia hạn bởi anti-sniping
            ps.setString(3, auction.getEndTime() != null
                    ? auction.getEndTime().format(FMT) : null);
            ps.setString(4, auction.getCurrentWinnerId()); // null nếu chưa ai bid
            ps.setString(5, auction.getId());              // Điều kiện WHERE
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] update error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Xóa phiên đấu giá và toàn bộ bids liên quan.
     *
     * <p><b>Thứ tự xóa quan trọng:</b>
     * Phải xóa bids trước (bảng con), rồi mới xóa auction (bảng cha).
     * Nếu đảo ngược, MySQL có thể báo lỗi foreign key constraint.</p>
     *
     * @param auctionId ID phiên cần xóa
     * @return {@code true} nếu xóa phiên thành công
     */
    public boolean delete(String auctionId) {
        try {
            // Bước 1: Xóa tất cả bids của phiên này trước
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM bids WHERE auction_id = ?")) {
                ps.setString(1, auctionId);
                int bids = ps.executeUpdate();
                System.out.println("[AuctionRepo] Deleted " + bids + " bids for: " + auctionId);
            }
            // Bước 2: Xóa phiên đấu giá
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM auctions WHERE id = ?")) {
                ps.setString(1, auctionId);
                int rows = ps.executeUpdate();
                System.out.println("[AuctionRepo] Deleted auction: " + auctionId);
                return rows > 0; // true nếu có row bị xóa
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] delete error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Cập nhật riêng trường {@code end_time} của một phiên.
     * Dùng khi Seller edit thời gian kết thúc trong AuctionListController.
     *
     * @param auctionId  ID phiên cần cập nhật
     * @param newEndTime Thời gian kết thúc mới
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean updateEndTime(String auctionId, java.time.LocalDateTime newEndTime) {
        String sql = "UPDATE auctions SET end_time = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newEndTime.format(FMT)); // Format LocalDateTime → "yyyy-MM-dd HH:mm:ss"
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
     * Dùng bởi ManageItemsController để hiển thị thời gian bắt đầu phiên.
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
                // Parse chuỗi MySQL về LocalDateTime, null nếu cột null trong DB
                return raw != null ? LocalDateTime.parse(raw, FMT) : null;
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] getStartTime error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Cập nhật riêng trường {@code start_time} của một phiên.
     * Dùng khi Seller lên lịch phiên qua ManageItemsController.showScheduleDialog().
     *
     * @param auctionId    ID phiên cần cập nhật
     * @param newStartTime Thời gian bắt đầu mới
     * @return {@code true} nếu cập nhật thành công
     */
    public boolean updateStartTime(String auctionId, LocalDateTime newStartTime) {
        String sql = "UPDATE auctions SET start_time = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStartTime.format(FMT)); // Format về chuỗi MySQL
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
     * Được gọi khi Bidder nhấn "Xóa lịch sử" trong ProfileController.
     *
     * @param bidderId ID của bidder cần xóa lịch sử
     * @return {@code true} nếu thao tác không gặp lỗi DB (kể cả khi 0 rows bị xóa)
     */
    public boolean clearBidHistory(String bidderId) {
        String sql = "DELETE FROM bids WHERE bidder_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, bidderId);
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] Xóa " + rows + " bids của: " + bidderId);
            return true; // Trả true kể cả rows=0 (không có bid nào để xóa)
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] clearBidHistory error: " + e.getMessage());
            return false;
        }
    }

    /**
     * Lấy tất cả lượt đặt giá trong các phiên thuộc về một seller.
     * Dùng bởi ProfileController để Seller xem lịch sử đấu giá của sản phẩm mình bán.
     *
     * @param sellerId ID của seller
     * @return danh sách {@link BidRecord} sắp xếp theo thời gian giảm dần
     */
    public List<BidRecord> findBidsBySeller(String sellerId) {
        List<BidRecord> list = new ArrayList<>();
        // JOIN 3 bảng: bids ← auctions ← items để lấy tên sản phẩm và danh mục
        // LEFT JOIN users để lấy tên bidder (có thể null nếu bidder bị xóa)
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
                if (bidderName == null) bidderName = "Ẩn danh"; // Bidder đã bị xóa
                // Ghép tên sản phẩm + tên bidder để hiển thị thân thiện
                list.add(new BidRecord(
                        rs.getString("auction_id"),
                        rs.getString("item_name") + " (" + bidderName + ")", // "MacBook Pro (bidder1)"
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
     * Dùng khi Seller nhấn "Xóa lịch sử" trong ProfileController.
     *
     * <p>Dùng subquery: xóa bids có auction_id thuộc phiên của seller đó.</p>
     *
     * @param sellerId ID của seller
     * @return {@code true} nếu thao tác không gặp lỗi DB
     */
    public boolean clearBidHistoryForSeller(String sellerId) {
        // Subquery: tìm tất cả auction_id của seller → xóa bids tương ứng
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
     * Ghi nhận một lượt đặt giá: INSERT vào bảng {@code bids}
     * và đồng thời UPDATE {@code current_price} trong bảng {@code auctions}.
     *
     * <p><b>Tại sao UPDATE auctions cùng lúc?</b>
     * Để đảm bảo khi load lại auction từ DB, current_price luôn phản ánh
     * giá cao nhất từng được ghi nhận, kể cả khi server restart.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    Số tiền đặt giá (VNĐ)
     * @return {@code true} nếu INSERT thành công
     */
    public boolean saveBid(String auctionId, String bidderId, double amount) {
        String bidId = java.util.UUID.randomUUID().toString(); // UUID mới cho mỗi bid
        System.out.println("[AuctionRepo] saveBid — auctionId=" + auctionId
                + " amount=" + amount);

        // Bước 1: INSERT bản ghi bid vào bảng bids
        String sql = "INSERT INTO bids(id, auction_id, bidder_id, amount) VALUES(?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, bidId);     // UUID mới
            ps.setString(2, auctionId); // Phiên đấu giá
            ps.setString(3, bidderId);  // Người đặt giá
            ps.setDouble(4, amount);    // Số tiền
            int rows = ps.executeUpdate();
            System.out.println("[AuctionRepo] bids INSERT rows=" + rows);

            // Bước 2: Cập nhật current_price trong bảng auctions
            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE auctions SET current_price = ? WHERE id = ?")) {
                upd.setDouble(1, amount);    // Giá mới nhất
                upd.setString(2, auctionId);
                int upRows = upd.executeUpdate();
                System.out.println("[AuctionRepo] auctions UPDATE rows=" + upRows
                        + " current_price=" + amount);

                // Bước 3: Verify — đọc lại DB để xác nhận UPDATE thành công
                try (PreparedStatement check = conn.prepareStatement(
                        "SELECT current_price FROM auctions WHERE id = ?")) {
                    check.setString(1, auctionId);
                    ResultSet rs = check.executeQuery();
                    if (rs.next()) {
                        System.out.println("[AuctionRepo] VERIFY current_price in DB = "
                                + rs.getDouble("current_price")); // In ra để debug
                    }
                }
            }
            return true;
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] saveBid ERROR: " + e.getMessage());
            e.printStackTrace(); // In stack trace đầy đủ để debug lỗi DB
            return false;
        }
    }

    /**
     * Lấy toàn bộ lịch sử đặt giá của một phiên, sắp xếp theo amount giảm dần.
     * Dùng bởi ItemDetailController và BiddingRoomController để hiển thị leaderboard.
     *
     * @param auctionId ID phiên cần truy vấn
     * @return danh sách {@link BidHistoryEntry} (người bid nhiều nhất lên đầu)
     */
    public List<BidHistoryEntry> findBidsByAuction(String auctionId) {
        List<BidHistoryEntry> list = new ArrayList<>();
        // JOIN bids với users để lấy tên hiển thị (full_name ưu tiên hơn username)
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
                // Ưu tiên hiển thị full_name, fallback về username
                String display   = (fullName != null && !fullName.isBlank()) ? fullName : username;
                list.add(new BidHistoryEntry(
                        display != null ? display : "Ẩn danh", // null nếu bidder bị xóa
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
     *
     * <p>Inner class vì chỉ AuctionRepository tạo ra và trả về — không dùng ở đâu khác.</p>
     */
    public static class BidHistoryEntry {
        /** Tên hiển thị của người đặt giá (full_name hoặc username). */
        public final String username;
        /** Số tiền đã đặt (VNĐ). */
        public final double amount;
        /** Timestamp dạng chuỗi "yyyy-MM-dd HH:mm:ss". */
        public final String timestamp;

        public BidHistoryEntry(String username, double amount, String timestamp) {
            this.username  = username;
            this.amount    = amount;
            this.timestamp = timestamp;
        }

        /**
         * Rút gọn timestamp còn "HH:mm" để hiển thị trên feed.
         * Ví dụ: "2024-01-15 14:30:00" → "14:30"
         */
        public String formatTime() {
            if (timestamp == null) return "—";
            try {
                return timestamp.substring(11, 16); // Cắt "HH:mm" từ vị trí 11-15
            } catch (Exception e) { return "—"; }
        }

        /**
         * Tạo chữ viết tắt tên để hiển thị avatar.
         * Ví dụ: "Nguyễn Hữu Minh" → "NM", "admin" → "AD"
         */
        public String initials() {
            if (username == null || username.isBlank()) return "?";
            String[] parts = username.trim().split("\\s+"); // Tách theo khoảng trắng
            if (parts.length >= 2)
                // 2 từ trở lên: lấy chữ đầu của từ đầu và từ cuối
                return ("" + parts[0].charAt(0) + parts[parts.length-1].charAt(0)).toUpperCase();
            // 1 từ: lấy 2 ký tự đầu
            return username.substring(0, Math.min(2, username.length())).toUpperCase();
        }
    }

    /**
     * Lấy toàn bộ lịch sử đặt giá của một bidder cụ thể.
     * Dùng bởi MyBidsController để Bidder xem lịch sử đặt giá của mình.
     *
     * @param bidderId ID của bidder cần truy vấn
     * @return danh sách {@link BidRecord} sắp xếp theo thời gian giảm dần
     */
    public List<BidRecord> findBidsByUser(String bidderId) {
        List<BidRecord> list = new ArrayList<>();
        // JOIN bids ← auctions ← items để lấy đủ thông tin hiển thị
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
                        rs.getString("auction_id"),    // ID phiên
                        rs.getString("item_name"),     // Tên sản phẩm
                        rs.getString("category"),      // ELECTRONICS / ART / VEHICLE
                        rs.getDouble("amount"),        // Số tiền bidder này đã đặt
                        rs.getDouble("current_price"), // Giá cao nhất hiện tại trong phiên
                        rs.getString("status"),        // Trạng thái phiên
                        rs.getString("timestamp")      // Khi nào đặt giá
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AuctionRepo] findBidsByUser error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Chuyển đổi một hàng {@link ResultSet} thành domain object {@link Auction}.
     *
     * <p><b>Logic tái tạo trạng thái:</b>
     * Sau khi tạo Auction object (mặc định OPEN), gọi start()/finish()/cancel()
     * để đưa về đúng trạng thái lưu trong DB. Đây là cách domain Auction
     * enforce logic chuyển trạng thái — không set status trực tiếp.</p>
     *
     * @param rs ResultSet đang trỏ tới hàng cần đọc
     * @return domain object {@link Auction} ở đúng trạng thái
     * @throws SQLException nếu có lỗi đọc dữ liệu từ ResultSet
     */
    private Auction mapRow(ResultSet rs) throws SQLException {
        String id           = rs.getString("id");
        String itemId       = rs.getString("item_id");
        double currentPrice = rs.getDouble("current_price"); // Giá cao nhất hiện tại
        String statusStr    = rs.getString("status");         // "OPEN", "RUNNING"...
        String endTimeStr   = rs.getString("end_time");       // Chuỗi datetime MySQL

        // Parse endTime — fallback 1 ngày từ bây giờ nếu null (bảo vệ UI không crash)
        LocalDateTime endTime = endTimeStr != null
                ? LocalDateTime.parse(endTimeStr, FMT)
                : LocalDateTime.now().plusDays(1);

        // Parse status enum — mặc định OPEN nếu không nhận ra
        AuctionStatus status = AuctionStatus.OPEN;
        try { status = AuctionStatus.valueOf(statusStr); } catch (Exception ignored) {}

        // Tạo Auction mới với ID từ DB — mặc định OPEN
        Auction auction = new Auction(id, itemId, currentPrice, endTime);

        // Tái tạo trạng thái bằng cách gọi methods (không set field trực tiếp)
        if (status == AuctionStatus.RUNNING) {
            auction.start(); // OPEN → RUNNING
        } else if (status == AuctionStatus.FINISHED) {
            auction.start();  // OPEN → RUNNING
            auction.finish(); // RUNNING → FINISHED
        } else if (status == AuctionStatus.CANCELED) {
            auction.cancel(); // OPEN → CANCELED
        }
        // PAID và OPEN: giữ nguyên trạng thái mặc định OPEN (hoặc xử lý thêm nếu cần)

        // Gán người đang dẫn đầu (nếu có)
        try {
            String winnerId = rs.getString("current_winner_id");
            if (winnerId != null && !winnerId.isBlank()) {
                auction.setCurrentWinnerId(winnerId); // Restore winner từ DB
            }
        } catch (Exception ignored) {} // Bỏ qua nếu cột không tồn tại

        return auction;
    }

    /**
     * DTO tổng hợp thông tin một lượt đặt giá kèm thông tin phiên và sản phẩm.
     * Dùng trong MyBidsController và ProfileController để hiển thị danh sách bid.
     *
     * <p>Inner class vì chỉ AuctionRepository tạo ra và các controller của bidder/seller dùng.</p>
     */
    public static class BidRecord {
        /** ID phiên đấu giá liên quan. */
        public final String auctionId;
        /** Tên sản phẩm đang đấu giá. */
        public final String itemName;
        /** Danh mục sản phẩm ("ELECTRONICS", "ART", "VEHICLE"). */
        public final String category;
        /** Trạng thái phiên ("RUNNING", "FINISHED", "CANCELED"...). */
        public final String status;
        /** Timestamp của lần đặt giá này. */
        public final String timestamp;
        /** Số tiền người dùng đã đặt trong lần này. */
        public final double myBid;
        /** Giá cao nhất hiện tại trong phiên (có thể > myBid nếu bị vượt qua). */
        public final double currentPrice;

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
         * @return true nếu bidder này đang dẫn đầu trong phiên RUNNING.
         * myBid >= currentPrice: giá của mình bằng giá cao nhất → đang thắng.
         */
        public boolean isLeading() {
            return myBid >= currentPrice && "RUNNING".equals(status);
        }
    }
}
