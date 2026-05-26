package com.bidvault.DATA;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Xử lý toàn bộ thao tác với bảng {@code auto_bids} trong MySQL.
 *
 * <p>Hỗ trợ lưu/cập nhật cấu hình auto-bid (UPSERT), truy vấn các auto-bid đang active
 * trong một phiên, vô hiệu hóa và xóa auto-bid.</p>
 */
public class AutoBidRepository {

    /** Kết nối JDBC tới database. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public AutoBidRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lưu hoặc cập nhật cấu hình auto-bid (UPSERT).
     * Sử dụng {@code ON DUPLICATE KEY UPDATE} của MySQL dựa trên ràng buộc
     * {@code UNIQUE KEY uq_auto_bid (auction_id, bidder_id)}.
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt auto-bid
     * @param maxBid    giá tối đa cho phép tự động đặt
     * @param increment bước tăng mỗi lần auto-bid kích hoạt
     * @return {@code true} nếu lưu thành công
     */
    public boolean save(String auctionId, String bidderId,
                        double maxBid, double increment) {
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

    /**
     * Lấy tất cả auto-bid đang active ({@code active = 1}) của một phiên,
     * sắp xếp theo thời gian tạo tăng dần (bidder đăng ký trước được ưu tiên trước).
     *
     * @param auctionId ID phiên cần truy vấn
     * @return danh sách {@link AutoBidRecord} đang active
     */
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

    /**
     * Vô hiệu hóa auto-bid của một bidder trong một phiên bằng cách đặt {@code active = 0}.
     * Dùng khi bidder đã chạm ngưỡng {@code max_bid} để không xử lý lại trong vòng lặp.
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người cần vô hiệu hóa auto-bid
     */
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

    /**
     * Xóa vĩnh viễn cấu hình auto-bid của một bidder trong một phiên.
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người cần xóa auto-bid
     */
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

    /**
     * DTO chứa thông tin cấu hình auto-bid của một bidder trong một phiên.
     *
     * @param bidderId  ID người đặt auto-bid
     * @param auctionId ID phiên đấu giá
     * @param maxBid    giá tối đa cho phép tự động đặt
     * @param increment bước tăng mỗi lần auto-bid kích hoạt
     */
    public record AutoBidRecord(String bidderId, String auctionId,
                                double maxBid, double increment) {}
}
