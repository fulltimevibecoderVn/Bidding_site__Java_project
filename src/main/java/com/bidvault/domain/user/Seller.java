package com.bidvault.domain.user;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Seller — đại diện cho người bán trong hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance:</b> Kế thừa User, bổ sung:
 * <ul>
 *   <li>{@code itemsForSale} — danh sách sản phẩm đang rao bán (cache in-memory)</li>
 *   <li>{@code revenue} — tổng doanh thu từ các phiên đấu giá thắng</li>
 * </ul>
 * </p>
 *
 * <p><b>Luồng sử dụng thực tế:</b>
 * <pre>
 *   1. Seller đăng nhập → AuthService trả về Seller object
 *   2. Seller tạo item → ManageItemsController → AuctionService.createAuction()
 *   3. Phiên kết thúc → AuctionScheduler gọi finishAuction()
 *   4. Seller xem doanh thu → ProfileController thống kê từ DB
 * </pre>
 * </p>
 */
public class Seller extends User {

    /**
     * Danh sách sản phẩm đang rao bán của Seller này.
     * Dùng {@code Object} vì tầng domain.user tránh phụ thuộc vào domain.item.
     * Thực tế được quản lý qua {@code ItemRepository} và {@code ManageItemsController}.
     */
    private List<Object> itemsForSale;

    /**
     * Tổng doanh thu (VNĐ) Seller kiếm được từ tất cả phiên đấu giá đã kết thúc.
     * Được cộng dồn qua {@link #addRevenue(double)} khi một phiên kết thúc có winner.
     */
    private double revenue;

    /**
     * Constructor đầy đủ — dùng khi tái tạo Seller từ database (có sẵn ID).
     *
     * @param id       UUID từ DB
     * @param username Tên đăng nhập
     * @param password Mật khẩu đã hash SHA-256
     */
    public Seller(String id, String username, String password) {
        super(id, username, password, UserRole.SELLER); // Gọi User constructor, gán role=SELLER
        this.itemsForSale = new ArrayList<>(); // Danh sách rỗng — load từ ItemRepository khi cần
        this.revenue      = 0.0;              // Doanh thu khởi điểm = 0
    }

    /**
     * Constructor rút gọn — dùng khi tạo Seller mới (chưa có ID).
     */
    public Seller(String username, String password) {
        this(null, username, password); // Truyền null → Entity tự sinh UUID
    }

    /**
     * Tạo sản phẩm mới để đưa lên đấu giá.
     *
     * <p><b>Lưu ý:</b> Phương thức này là phiên bản domain-layer đơn giản (chỉ validate).
     * Logic tạo sản phẩm thực tế dùng {@code ItemFactory.createItem()} + {@code ItemRepository.save()}
     * qua {@code AuctionService.createAuction()}.</p>
     *
     * @param name       Tên sản phẩm — không được rỗng
     * @param description Mô tả sản phẩm
     * @param startPrice  Giá khởi điểm — phải > 0
     * @return Object sản phẩm đã tạo (null trong phiên bản hiện tại — xem lưu ý)
     */
    public Object createItem(String name, String description, double startPrice) {
        // Validate tên sản phẩm
        if (name == null || name.isBlank()) {
            System.out.println("[ITEM] Lỗi: Tên sản phẩm không được để trống!");
            return null;
        }
        // Validate giá khởi điểm
        if (startPrice <= 0) {
            System.out.println("[ITEM] Lỗi: Giá khởi điểm phải lớn hơn 0!");
            return null;
        }
        System.out.println("[ITEM] Đã tạo sản phẩm: " + name + " | Giá khởi điểm: " + startPrice);
        markUpdated(); // Ghi nhận thời điểm thay đổi
        return null;   // Thực tế trả về Item object — tạm null vì logic nằm ở AuctionService
    }

    /**
     * Xóa sản phẩm khỏi danh sách rao bán.
     *
     * <p>Thực tế xóa khỏi DB qua {@code ItemRepository.delete()} —
     * phương thức này chỉ log và validate.</p>
     *
     * @param itemId ID sản phẩm cần xóa
     */
    public void removeItem(String itemId) {
        // Validate itemId trước khi xử lý
        if (itemId == null || itemId.isBlank()) {
            System.out.println("[ITEM] Lỗi: ItemId không hợp lệ!");
            return;
        }
        System.out.println("[ITEM] Yêu cầu xóa sản phẩm có ID: " + itemId);
        // Thực tế: itemsForSale.removeIf(item -> item.getId().equals(itemId))
    }

    /**
     * Cộng doanh thu vào tổng của Seller sau khi phiên đấu giá kết thúc.
     *
     * @param amount Số tiền thắng của phiên (= giá cuối cùng) — phải > 0
     */
    public void addRevenue(double amount) {
        if (amount <= 0) {
            System.out.println("[REVENUE] Lỗi: Số tiền doanh thu phải lớn hơn 0!");
            return;
        }
        this.revenue += amount; // Cộng dồn vào tổng doanh thu
        markUpdated();          // Ghi nhận thay đổi
        System.out.println("[REVENUE] Doanh thu mới: " + revenue + " VNĐ");
    }

    /**
     * In thông tin Seller ra console (override từ User).
     * Hiển thị: ID, username, email, họ tên, số sản phẩm, doanh thu, trạng thái đăng nhập.
     */
    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN SELLER ======");
        System.out.println("ID         : " + id);
        System.out.println("Username   : " + username);
        System.out.println("Email      : " + email);
        System.out.println("Họ tên     : " + fullName);
        System.out.println("Số SP bán  : " + itemsForSale.size()); // Số sản phẩm hiện tại
        System.out.println("Doanh thu  : " + revenue + " VNĐ");
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không"));
        System.out.println("==============================");
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    /**
     * @return Danh sách sản phẩm đang rao bán — read-only để bảo vệ dữ liệu nội bộ.
     */
    public List<Object> getItemsForSale() {
        return Collections.unmodifiableList(itemsForSale); // Không thể add/remove từ ngoài
    }

    /** @return Tổng doanh thu tích lũy (VNĐ). */
    public double getRevenue() { return revenue; }

    /** @return Chuỗi tóm tắt Seller{id, username, revenue}. */
    @Override
    public String toString() {
        return "Seller{id='" + id + "', username='" + username + "', revenue=" + revenue + '}';
    }
}
