package com.bidvault.DATA;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AutoBidRepository {

    private final Connection conn;

    public AutoBidRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    // ── Lưu hoặc cập nhật auto-bid (UPSERT) ─────────────────────
    public boolean save(String auctionId, String bidderId,
                        double maxBid, double increment) {
        // MySQL UPSERT: ON DUPLICATE KEY UPDATE (thay vì ON CONFLICT của SQLite)
        String sql = """
            INSERT INTO auto_bids(id, auction_id, bidder_id, max_bid, increment, active)
            VALUES (?, ?, ?, ?, ?, 1)
            ON DUPLICATE KEY UPDATE
                max_bid   = VALUES(max_bid),
                increment = VALUES(increment),
                active    = 1
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, UUID.randomUUID().toString());
            ps.setString(2, auctionId);
            ps.setString(3, bidderId);
            ps.setDouble(4, maxBid);
            ps.setDouble(5, increment);
            ps.executeUpdate();
            System.out.println("[AutoBidRepo] Saved: bidder=" + bidderId
                    + " maxBid=" + maxBid + " increment=" + increment);
            return true;
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] save error: " + e.getMessage());
            return false;
        }
    }

    // ── Lấy tất cả auto-bid đang active của một phiên ───────────
    public List<AutoBidRecord> findActiveByAuction(String auctionId) {
        List<AutoBidRecord> list = new ArrayList<>();
        String sql = """
            SELECT bidder_id, max_bid, increment, created_at
            FROM auto_bids
            WHERE auction_id = ? AND active = 1
            ORDER BY created_at ASC
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new AutoBidRecord(
                        rs.getString("bidder_id"),
                        auctionId,
                        rs.getDouble("max_bid"),
                        rs.getDouble("increment")
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] findActive error: " + e.getMessage());
        }
        return list;
    }

    // ── Vô hiệu hóa auto-bid ─────────────────────────────────────
    public void deactivate(String auctionId, String bidderId) {
        String sql = "UPDATE auto_bids SET active=0 WHERE auction_id=? AND bidder_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ps.setString(2, bidderId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] deactivate error: " + e.getMessage());
        }
    }

    // ── Xóa auto-bid ─────────────────────────────────────────────
    public void delete(String auctionId, String bidderId) {
        String sql = "DELETE FROM auto_bids WHERE auction_id=? AND bidder_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ps.setString(2, bidderId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] delete error: " + e.getMessage());
        }
    }

    public record AutoBidRecord(String bidderId, String auctionId,
                                double maxBid, double increment) {}
}