package com.bidvault.USER_HIERACHY;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Admin — đại diện cho quản trị viên hệ thống đấu giá.
 *
 * <p>Admin có toàn quyền kiểm soát hệ thống:</p>
 * <ul>
 *   <li>Quản lý người dùng: khóa, mở khóa, xóa tài khoản</li>
 *   <li>Quản lý phiên đấu giá: xem, can thiệp khi cần</li>
 *   <li>Xem thống kê toàn hệ thống</li>
 * </ul>
 *
 * <p>Cây kế thừa: {@code Entity → User → Admin}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see User
 */
public class Admin extends User {

    /**
     * Danh sách quyền hạn đặc biệt của Admin.
     * Ví dụ: {@code "BAN_USER"}, {@code "CANCEL_AUCTION"}, {@code "VIEW_REPORTS"}.
     */
    private List<String> permissions;

    /**
     * Tạo Admin với đầy đủ thông tin.
     * Role tự động đặt là {@link UserRole#ADMIN}.
     * Danh sách quyền ban đầu rỗng — cấp quyền qua {@link #addPermission}.
     *
     * @param id       ID quản trị viên (null → tự sinh UUID)
     * @param username Tên đăng nhập
     * @param password Mật khẩu (đã hash)
     */
    public Admin(String id, String username, String password) {
        super(id, username, password, UserRole.ADMIN);
        this.permissions = new ArrayList<>();
    }

    /**
     * Tạo Admin không cần ID (tự sinh UUID).
     *
     * @param username Tên đăng nhập
     * @param password Mật khẩu
     */
    public Admin(String username, String password) {
        this(null, username, password);
    }

    /**
     * Thực hiện tác vụ quản trị trên một người dùng.
     *
     * <p>Hành động tương ứng với {@link AdminAction}:</p>
     * <ul>
     *   <li>{@code ACTIVATE}   → mở khóa tài khoản</li>
     *   <li>{@code DEACTIVATE} → khóa tài khoản và đăng xuất ngay</li>
     *   <li>{@code DELETE}     → yêu cầu xóa (xóa thực sự ở AuctionManager)</li>
     *   <li>{@code VIEW}       → in thông tin người dùng</li>
     * </ul>
     *
     * @param user   Người dùng bị tác động — không được null
     * @param action Hành động quản trị — không được null
     */
    public void manageUser(User user, AdminAction action) {
        if (user == null) { System.out.println("[ADMIN] Lỗi: User không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }

        switch (action) {
            case ACTIVATE   -> System.out.println("[ADMIN] Đã kích hoạt tài khoản: " + user.getUsername());
            case DEACTIVATE -> { user.logout(); System.out.println("[ADMIN] Đã khóa tài khoản: " + user.getUsername()); }
            case DELETE     -> System.out.println("[ADMIN] Yêu cầu xóa tài khoản: " + user.getUsername());
            case VIEW       -> user.printInfo(); // Polymorphism: tự gọi đúng lớp con
            default         -> System.out.println("[ADMIN] Hành động không được hỗ trợ: " + action);
        }
        markUpdated();
    }

    /**
     * Thực hiện tác vụ quản trị trên một phiên đấu giá.
     *
     * @param auction Phiên đấu giá cần quản lý — không được null
     * @param action  Hành động quản trị — không được null
     */
    public void manageAuction(Object auction, AdminAction action) {
        if (auction == null) { System.out.println("[ADMIN] Lỗi: Phiên đấu giá không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }
        System.out.println("[ADMIN] Thực hiện hành động " + action + " trên phiên đấu giá.");
        markUpdated();
    }

    /**
     * Xem thống kê tổng quan của toàn bộ hệ thống (tổng user, phiên đấu giá, giao dịch...).
     * Dữ liệu được lấy từ {@code AuctionManager} Singleton.
     */
    public void viewSystemStats() {
        System.out.println("====== THỐNG KÊ HỆ THỐNG ======");
        System.out.println("(Chức năng cần tích hợp với AuctionManager)");
        System.out.println("================================");
    }

    /**
     * Thêm một quyền hạn vào danh sách quyền của Admin.
     *
     * @param permission Tên quyền — ví dụ: {@code "BAN_USER"}, {@code "VIEW_REPORTS"}
     */
    public void addPermission(String permission) {
        if (permission == null || permission.isBlank()) {
            System.out.println("[ADMIN] Lỗi: Tên quyền không hợp lệ!");
            return;
        }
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
     * @return {@code true} nếu Admin có quyền đó
     */
    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    /** In thông tin Admin ra console, bao gồm danh sách quyền hạn. */
    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN ADMIN ======");
        System.out.println("ID         : " + id);
        System.out.println("Username   : " + username);
        System.out.println("Email      : " + email);
        System.out.println("Họ tên     : " + fullName);
        System.out.println("Quyền hạn  : " + permissions);
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không"));
        System.out.println("=============================");
    }

    /**
     * @return Danh sách quyền hạn của Admin (chỉ đọc).
     */
    public List<String> getPermissions() {
        return Collections.unmodifiableList(permissions);
    }

    /** @return Chuỗi dạng {@code "Admin{id='...', username='...', permissions=[...]}"}. */
    @Override
    public String toString() {
        return "Admin{id='" + id + "', username='" + username + "', permissions=" + permissions + '}';
    }
}
