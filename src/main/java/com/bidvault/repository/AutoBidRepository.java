package com.bidvault.repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Xử lý toàn bộ thao tác với bảng {@code auto_bids} trong MySQL.
 *
 * <p><b>Mục đích:</b> Lưu trữ và truy vấn cấu hình đặt giá tự động của Bidder.
 * Mỗi Bidder có thể có tối đa 1 auto-bid active cho mỗi phiên đấu giá.</p>
 *
 * <p><b>UPSERT Pattern:</b> {@link #save(String, String, double, double)} dùng
 * "INSERT ... ON DUPLICATE KEY UPDATE" để tạo mới hoặc cập nhật cấu hình.
 * Nhờ UNIQUE KEY (auction_id, bidder_id) trong schema.</p>
 *
 * <p><b>Luồng auto-bid:</b>
 * <pre>
 *   1. Bidder gửi SET_AUTO_BID → ServerClient.saveAutoBid()
 *   2. → AutoBidRepository.save() (UPSERT vào DB)
 *   3. Khi có bid mới → AuctionService.processAutoBidsFromDb(auctionId)
 *   4. → AutoBidRepository.findActiveByAuction(auctionId) — lấy danh sách
 *   5. → AuctionService tự động đặt giá cho từng AutoBid còn active
 *   6. Nếu giá vượt maxBid → AutoBidRepository.deactivate()
 * </pre>
 * </p>
 */
public class AutoBidRepository {

    /** Kết nối JDBC tới database — lấy từ DatabaseManager Singleton. */
    private final Connection conn;

    /**
     * Khởi tạo repository, lấy kết nối từ {@link DatabaseManager}.
     */
    public AutoBidRepository() {
        this.conn = DatabaseManager.getInstance().getConnection();
    }

    /**
     * Lưu hoặc cập nhật cấu hình auto-bid (UPSERT).
     *
     * <p><b>UPSERT là gì?</b>
     * "INSERT ... ON DUPLICATE KEY UPDATE": nếu đã có bản ghi với cùng
     * (auction_id, bidder_id) → UPDATE thay vì INSERT lại.
     * Nhờ đó Bidder có thể thay đổi maxBid/increment mà không cần xóa cũ.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt auto-bid
     * @param maxBid    giá tối đa chấp nhận — hệ thống không đặt vượt quá ngưỡng này
     * @param increment bước tăng giá mỗi lần auto-bid kích hoạt (nextBid = currentPrice + increment)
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
        // ON DUPLICATE KEY: nếu trùng (auction_id, bidder_id) → chỉ cập nhật max_bid, increment, active=1
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, UUID.randomUUID().toString()); // UUID mới (chỉ dùng khi INSERT)
            ps.setString(2, auctionId);                    // Phiên đấu giá
            ps.setString(3, bidderId);                     // Người đặt auto-bid
            ps.setDouble(4, maxBid);                       // Giá tối đa
            ps.setDouble(5, increment);                    // Bước tăng giá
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
     * Lấy tất cả auto-bid đang active ({@code active = 1}) của một phiên.
     * Dùng bởi {@code AuctionService.processAutoBidsFromDb()} sau mỗi lần có bid mới.
     *
     * <p>Sắp xếp theo {@code created_at ASC}: đăng ký trước được xử lý trước
     * (giải quyết xung đột ưu tiên khi 2 auto-bid có maxBid như nhau).</p>
     *
     * @param auctionId ID phiên cần truy vấn
     * @return danh sách {@link AutoBidRecord} đang active, sắp xếp từ cũ nhất đến mới nhất
     */
    public List<AutoBidRecord> findActiveByAuction(String auctionId) {
        List<AutoBidRecord> list = new ArrayList<>();
        String sql = """
            SELECT bidder_id, max_bid, increment, created_at
            FROM auto_bids
            WHERE auction_id = ? AND active = 1
            ORDER BY created_at ASC
            """;
        // active = 1: chỉ lấy các auto-bid chưa bị deactivate
        // ORDER BY created_at ASC: đăng ký sớm hơn ưu tiên hơn
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                // Tạo record DTO từ kết quả query
                list.add(new AutoBidRecord(
                        rs.getString("bidder_id"),    // Người đặt auto-bid
                        auctionId,                    // Phiên đấu giá (từ tham số, không cần đọc lại)
                        rs.getDouble("max_bid"),      // Giá tối đa
                        rs.getDouble("increment")     // Bước tăng giá
                ));
            }
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] findActive error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Vô hiệu hóa auto-bid của một bidder trong một phiên (active → 0).
     *
     * <p>Được gọi khi:
     * <ul>
     *   <li>Giá vượt quá maxBid của Bidder — AuctionService.processAutoBidsFromDb()</li>
     *   <li>Bidder hủy auto-bid qua giao diện — ServerClient.saveAutoBid() với maxBid=0</li>
     * </ul>
     * </p>
     *
     * <p><b>Vô hiệu hóa vs Xóa:</b> Deactivate giữ lại bản ghi để audit trail.
     * Dùng {@link #delete(String, String)} nếu muốn xóa vĩnh viễn.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người cần vô hiệu hóa auto-bid
     */
    public void deactivate(String auctionId, String bidderId) {
        String sql = "UPDATE auto_bids SET active=0 WHERE auction_id=? AND bidder_id=?";
        // SET active=0: đánh dấu không còn active thay vì xóa
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, auctionId);
            ps.setString(2, bidderId);
            ps.executeUpdate();
            // Không log ở đây vì được gọi thường xuyên — tránh spam log
        } catch (SQLException e) {
            System.err.println("[AutoBidRepo] deactivate error: " + e.getMessage());
        }
    }

    /**
     * Xóa vĩnh viễn cấu hình auto-bid của một bidder trong một phiên.
     * Dùng khi cần dọn dẹp dữ liệu hoàn toàn (không dùng audit trail).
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
     * <p><b>Java Record (Java 16+):</b> Tự động sinh constructor, getters,
     * equals(), hashCode(), toString() — không cần viết tay.
     * Phù hợp cho DTO không thay đổi sau khi tạo (immutable).</p>
     *
     * @param bidderId  ID người đặt auto-bid
     * @param auctionId ID phiên đấu giá
     * @param maxBid    giá tối đa chấp nhận đặt tự động
     * @param increment bước tăng giá mỗi lần auto-bid kích hoạt
     */
    public record AutoBidRecord(String bidderId, String auctionId,
                                double maxBid, double increment) {}
}
