package com.bidvault.domain.user;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Admin — đại diện cho quản trị viên hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance:</b> Kế thừa User, thêm danh sách {@code permissions}
 * để kiểm soát quyền hạn chi tiết của từng Admin.</p>
 *
 * <p><b>Quyền hạn của Admin:</b>
 * <ul>
 *   <li>Khóa / mở khóa tài khoản Bidder hoặc Seller</li>
 *   <li>Xem và hủy bất kỳ phiên đấu giá nào</li>
 *   <li>Xem thống kê toàn hệ thống</li>
 *   <li>Đổi vai trò người dùng (BIDDER ↔ SELLER)</li>
 * </ul>
 * </p>
 *
 * <p><b>Trong giao diện JavaFX:</b> Admin được load vào {@code AdminAuctionsController}
 * và {@code UserManagementController} sau khi đăng nhập.</p>
 *
 * @see User
 * @see AdminAction
 */
public class Admin extends User {

    /**
     * Danh sách quyền hạn cụ thể của Admin này.
     * Ví dụ: "MANAGE_USERS", "VIEW_STATS", "CANCEL_AUCTION".
     * Hiện tại chưa enforce ở tầng nghiệp vụ — để dành mở rộng RBAC (Role-Based Access Control).
     */
    private List<String> permissions;

    /**
     * Constructor đầy đủ — dùng khi tái tạo Admin từ database (có sẵn ID).
     *
     * @param id       UUID từ DB
     * @param username Tên đăng nhập (thường là "admin")
     * @param password Mật khẩu đã hash SHA-256
     */
    public Admin(String id, String username, String password) {
        super(id, username, password, UserRole.ADMIN); // Gọi User constructor, gán role=ADMIN
        this.permissions = new ArrayList<>(); // Danh sách quyền rỗng — thêm qua addPermission()
    }

    /**
     * Constructor rút gọn — dùng khi tạo Admin mới (chưa có ID).
     */
    public Admin(String username, String password) {
        this(null, username, password); // Entity tự sinh UUID
    }

    /**
     * Thực hiện hành động quản trị trên một tài khoản User.
     *
     * <p><b>Các hành động hỗ trợ:</b>
     * <ul>
     *   <li>{@code ACTIVATE} — Thông báo kích hoạt (thực tế cập nhật DB qua UserRepository)</li>
     *   <li>{@code DEACTIVATE} — Gọi user.logout() để đăng xuất ngay + thông báo khóa</li>
     *   <li>{@code DELETE} — Thông báo xóa (thực tế xóa qua UserRepository)</li>
     *   <li>{@code VIEW} — In thông tin user ra console qua printInfo()</li>
     * </ul>
     * </p>
     *
     * <p><b>Thực tế trong hệ thống:</b> UserManagementController gọi trực tiếp
     * {@code userRepository.ban()}, {@code userRepository.delete()} — phương thức này
     * chủ yếu phục vụ demo OOP domain logic.</p>
     *
     * @param user   User cần quản lý — null sẽ bị từ chối
     * @param action Hành động muốn thực hiện — null sẽ bị từ chối
     */
    public void manageUser(User user, AdminAction action) {
        // Validate đầu vào
        if (user == null) { System.out.println("[ADMIN] Lỗi: User không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }

        // Xử lý từng hành động bằng switch expression (Java 14+)
        switch (action) {
            // ACTIVATE: Kích hoạt tài khoản (thực tế cần set banned=false + lưu DB)
            case ACTIVATE   -> System.out.println("[ADMIN] Đã kích hoạt tài khoản: " + user.getUsername());

            // DEACTIVATE: Đăng xuất ngay lập tức + thông báo khóa
            case DEACTIVATE -> { user.logout(); System.out.println("[ADMIN] Đã khóa tài khoản: " + user.getUsername()); }

            // DELETE: Xóa vĩnh viễn (thực tế cần xóa khỏi DB + cascade xóa bids)
            case DELETE     -> System.out.println("[ADMIN] Yêu cầu xóa tài khoản: " + user.getUsername());

            // VIEW: In thông tin chi tiết — gọi printInfo() đa hình (Bidder/Seller/Admin)
            case VIEW       -> user.printInfo();

            // Trường hợp không xác định — dự phòng nếu enum mở rộng thêm
            default         -> System.out.println("[ADMIN] Hành động không được hỗ trợ: " + action);
        }
        markUpdated(); // Ghi nhận Admin đã thực hiện hành động
    }

    /**
     * Thực hiện hành động quản trị trên một phiên đấu giá.
     *
     * <p>Thực tế trong hệ thống, Admin dùng {@code AdminAuctionsController}
     * gọi trực tiếp {@code AuctionService.cancelAuction()} / {@code deleteAuction()}.</p>
     *
     * @param auction Object phiên đấu giá — dùng Object để tránh circular import
     * @param action  Hành động muốn thực hiện
     */
    public void manageAuction(Object auction, AdminAction action) {
        if (auction == null) { System.out.println("[ADMIN] Lỗi: Phiên đấu giá không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }
        System.out.println("[ADMIN] Thực hiện hành động " + action + " trên phiên đấu giá.");
        markUpdated();
    }

    /**
     * Hiển thị thống kê hệ thống (tổng quan).
     * Thực tế: dữ liệu lấy từ DB qua AuctionRepository, UserRepository.
     */
    public void viewSystemStats() {
        System.out.println("====== THỐNG KÊ HỆ THỐNG ======");
        System.out.println("(Chức năng cần tích hợp với AuctionManager)");
        System.out.println("================================");
    }

    /**
     * Cấp thêm một quyền hạn cho Admin này.
     * Tránh cấp quyền trùng lặp — kiểm tra trước khi thêm.
     *
     * @param permission Tên quyền (không được null/rỗng)
     */
    public void addPermission(String permission) {
        if (permission == null || permission.isBlank()) {
            System.out.println("[ADMIN] Lỗi: Tên quyền không hợp lệ!");
            return;
        }
        // Chỉ thêm nếu chưa có — tránh trùng lặp trong danh sách
        if (!permissions.contains(permission)) {
            permissions.add(permission);
            markUpdated();
            System.out.println("[ADMIN] Đã cấp quyền: " + permission);
        } else {
            System.out.println("[ADMIN] Quyền đã tồn tại: " + permission);
        }
    }

    /**
     * Kiểm tra Admin có quyền hạn cụ thể không.
     *
     * @param permission Tên quyền cần kiểm tra
     * @return true nếu Admin có quyền này
     */
    public boolean hasPermission(String permission) {
        return permissions.contains(permission); // Tìm kiếm tuyến tính trong List
    }

    /**
     * In thông tin Admin ra console (override từ User).
     */
    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN ADMIN ======");
        System.out.println("ID         : " + id);
        System.out.println("Username   : " + username);
        System.out.println("Email      : " + email);
        System.out.println("Họ tên     : " + fullName);
        System.out.println("Quyền hạn  : " + permissions); // In toàn bộ danh sách quyền
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không"));
        System.out.println("=============================");
    }

    /**
     * @return Danh sách quyền hạn — read-only để bảo vệ dữ liệu.
     */
    public List<String> getPermissions() {
        return Collections.unmodifiableList(permissions); // Không thể sửa từ bên ngoài
    }

    /** @return Chuỗi tóm tắt Admin{id, username, permissions}. */
    @Override
    public String toString() {
        return "Admin{id='" + id + "', username='" + username + "', permissions=" + permissions + '}';
    }
}
