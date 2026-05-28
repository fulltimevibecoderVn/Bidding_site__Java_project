package com.bidvault.domain.user;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Admin — đại diện cho quản trị viên hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see User
 */
public class Admin extends User {

    private List<String> permissions;

    public Admin(String id, String username, String password) {
        super(id, username, password, UserRole.ADMIN);
        this.permissions = new ArrayList<>();
    }

    public Admin(String username, String password) {
        this(null, username, password);
    }

    public void manageUser(User user, AdminAction action) {
        if (user == null) { System.out.println("[ADMIN] Lỗi: User không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }

        switch (action) {
            case ACTIVATE   -> System.out.println("[ADMIN] Đã kích hoạt tài khoản: " + user.getUsername());
            case DEACTIVATE -> { user.logout(); System.out.println("[ADMIN] Đã khóa tài khoản: " + user.getUsername()); }
            case DELETE     -> System.out.println("[ADMIN] Yêu cầu xóa tài khoản: " + user.getUsername());
            case VIEW       -> user.printInfo();
            default         -> System.out.println("[ADMIN] Hành động không được hỗ trợ: " + action);
        }
        markUpdated();
    }

    public void manageAuction(Object auction, AdminAction action) {
        if (auction == null) { System.out.println("[ADMIN] Lỗi: Phiên đấu giá không tồn tại!"); return; }
        if (action == null) { System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); return; }
        System.out.println("[ADMIN] Thực hiện hành động " + action + " trên phiên đấu giá.");
        markUpdated();
    }

    public void viewSystemStats() {
        System.out.println("====== THỐNG KÊ HỆ THỐNG ======");
        System.out.println("(Chức năng cần tích hợp với AuctionManager)");
        System.out.println("================================");
    }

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

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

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

    public List<String> getPermissions() {
        return Collections.unmodifiableList(permissions);
    }

    @Override
    public String toString() {
        return "Admin{id='" + id + "', username='" + username + "', permissions=" + permissions + '}';
    }
}
