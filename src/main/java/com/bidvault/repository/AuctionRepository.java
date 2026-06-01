package com.bidvault.repository;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class AuctionRepository {

    // Định dạng datetime thống nhất giữa Java và MySQL.
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Connection conn;

    public AuctionRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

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

    public boolean delete(String auctionId) {
        try {

            // Xóa bid trước để tránh dữ liệu mồ côi.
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

    public boolean saveBid(String auctionId, String bidderId, double amount) {
        String bidId = java.util.UUID.randomUUID().toString();
        System.out.println("[AuctionRepo] saveBid — auctionId=" + auctionId
                + " amount=" + amount);

        // Lưu lịch sử bid, sau đó cập nhật giá hiện tại của phiên.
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

    public static class BidHistoryEntry {

        public final String username;

        public final double amount;

        public final String timestamp;

        public BidHistoryEntry(String username, double amount, String timestamp) {
            this.username  = username;
            this.amount    = amount;
            this.timestamp = timestamp;
        }

        public String formatTime() {
            if (timestamp == null) return "—";
            try {
                return timestamp.substring(11, 16);
            } catch (Exception e) { return "—"; }
        }

        public String initials() {
            if (username == null || username.isBlank()) return "?";
            String[] parts = username.trim().split("\\s+");
            if (parts.length >= 2)

                return ("" + parts[0].charAt(0) + parts[parts.length-1].charAt(0)).toUpperCase();

            return username.substring(0, Math.min(2, username.length())).toUpperCase();
        }
    }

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

        // Khôi phục trạng thái domain object từ dữ liệu trong DB.
        if (status == AuctionStatus.RUNNING) {
            auction.start();
        } else if (status == AuctionStatus.FINISHED) {
            auction.start();
            auction.finish();
        } else if (status == AuctionStatus.CANCELED) {
            auction.cancel();
        }

        try {
            String winnerId = rs.getString("current_winner_id");
            if (winnerId != null && !winnerId.isBlank()) {
                auction.setCurrentWinnerId(winnerId);
            }
        } catch (Exception ignored) {}

        return auction;
    }

    public static class BidRecord {

        public final String auctionId;

        public final String itemName;

        public final String category;

        public final String status;

        public final String timestamp;

        public final double myBid;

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

        public boolean isLeading() {
            return myBid >= currentPrice && "RUNNING".equals(status);
        }
    }
}
