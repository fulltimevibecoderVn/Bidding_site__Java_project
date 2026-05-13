package com.bidvault.USER_HIERACHY; // Khai báo package chứa các lớp thực thể

import com.bidvault.USER_HIERACHY.AdminAction;
import com.bidvault.abstract_base_cases.Entity;

import java.util.ArrayList;   // Import ArrayList để tạo danh sách quyền động
import java.util.Collections; // Import Collections để bảo vệ danh sách quyền khi trả về
import java.util.List;        // Import interface List để khai báo kiểu

/**
 * Lớp Admin - đại diện cho quản trị viên hệ thống đấu giá.
 *
 * <p>Admin có toàn quyền kiểm soát hệ thống:</p>
 * <ul>
 *   <li>Quản lý người dùng (khóa, mở khóa, xóa tài khoản)</li>
 *   <li>Quản lý phiên đấu giá (tạm dừng, hủy, kéo dài)</li>
 *   <li>Xem thống kê toàn hệ thống</li>
 * </ul>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → User → Admin
 * </pre>
 *
 * <p><b>Lưu ý thiết kế:</b> Trong hệ thống thực tế, các thao tác của Admin
 * cần được ghi log (audit trail) để truy vết sau này.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see User
 * @see Bidder
 * @see Seller
 */
public class Admin extends User { // Admin kế thừa User, đại diện quản trị viên

    // FIELDS (Thuộc tính riêng của Admin)
    /**
     * Danh sách các quyền hạn đặc biệt mà Admin này được cấp.
     *
     * <p>Dùng chuỗi để mô tả quyền, ví dụ:
     * {@code "BAN_USER"}, {@code "CANCEL_AUCTION"}, {@code "VIEW_REPORTS"}.</p>
     *
     * <p>Trong hệ thống nâng cao có thể thay bằng enum Permission hoặc
     * role-based access control (RBAC).</p>
     */
    private List<String> permissions; // Danh sách quyền hạn của Admin

    // =========================================================
    // CONSTRUCTORS
    // =========================================================

    /**
     * Constructor đầy đủ: tạo Admin với id, username và password.
     *
     * <p>Role tự động được đặt là {@link UserRole#ADMIN}.
     * Danh sách quyền ban đầu rỗng; cần cấp quyền sau qua {@link #addPermission}.</p>
     *
     * @param id       Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param username Tên đăng nhập của admin.
     * @param password Mật khẩu của admin.
     */
    public Admin(String id, String username, String password) { // Constructor đầy đủ
        super(id, username, password, UserRole.ADMIN); // Gọi constructor User với role=ADMIN
        this.permissions = new ArrayList<>(); // Khởi tạo danh sách quyền rỗng ban đầu
    }

    /**
     * Constructor rút gọn: tự sinh UUID.
     *
     * @param username Tên đăng nhập.
     * @param password Mật khẩu.
     */
    public Admin(String username, String password) { // Constructor không cần id
        this(null, username, password); // Gọi constructor đầy đủ, id=null → tự sinh UUID
    }

    // =========================================================
    // BUSINESS METHODS (Nghiệp vụ chính)
    // =========================================================

    /**
     * Thực hiện tác vụ quản trị trên một người dùng.
     *
     * <p>Dựa vào {@link AdminAction} để xác định hành động cần làm:</p>
     * <ul>
     *   <li>{@code ACTIVATE}   → mở khóa tài khoản</li>
     *   <li>{@code DEACTIVATE} → khóa tài khoản (người dùng không thể đăng nhập)</li>
     *   <li>{@code DELETE}     → xóa tài khoản khỏi hệ thống</li>
     *   <li>{@code VIEW}       → in thông tin người dùng</li>
     * </ul>
     *
     * @param user   Người dùng bị tác động ({@link User}).
     * @param action Hành động quản trị ({@link AdminAction}).
     */
    public void manageUser(User user, AdminAction action) { // Quản lý một người dùng
        // Kiểm tra đầu vào không được null
        if (user == null) { // Nếu không có user
            System.out.println("[ADMIN] Lỗi: User không tồn tại!"); // In lỗi
            return; // Thoát sớm
        }
        if (action == null) { // Nếu không có hành động
            System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); // In lỗi
            return; // Thoát sớm
        }

        // Dùng switch để xử lý từng loại hành động
        switch (action) { // Kiểm tra loại hành động
            case ACTIVATE: // Trường hợp kích hoạt tài khoản
                // TODO: Thêm field isActive vào User và cập nhật ở đây
                System.out.println("[ADMIN] Đã kích hoạt tài khoản: " + user.getUsername()); // Thông báo
                break; // Kết thúc case ACTIVATE

            case DEACTIVATE: // Trường hợp khóa tài khoản
                user.logout(); // Đăng xuất người dùng ngay lập tức nếu đang online
                System.out.println("[ADMIN] Đã khóa tài khoản: " + user.getUsername()); // Thông báo
                break; // Kết thúc case DEACTIVATE

            case DELETE: // Trường hợp xóa tài khoản
                // Việc xóa thực sự cần thực hiện ở AuctionManager (xóa khỏi Map users)
                System.out.println("[ADMIN] Yêu cầu xóa tài khoản: " + user.getUsername()); // Thông báo
                break; // Kết thúc case DELETE

            case VIEW: // Trường hợp xem thông tin
                user.printInfo(); // Gọi printInfo() của user (Polymorphism: tự gọi đúng lớp con)
                break; // Kết thúc case VIEW

            default: // Trường hợp không khớp action nào (an toàn phòng ngừa)
                System.out.println("[ADMIN] Hành động không được hỗ trợ: " + action); // Thông báo
                break; // Kết thúc default
        }

        markUpdated(); // Cập nhật thời gian thay đổi của Admin sau mỗi hành động
    }

    /**
     * Thực hiện tác vụ quản trị trên một phiên đấu giá.
     *
     * <p>Nhận {@code Object} thay vì {@code Auction} để tránh circular import.
     * Khi có class {@code Auction}, thay kiểu tham số thành {@code Auction auction}.</p>
     *
     * @param auction Phiên đấu giá cần quản lý (kiểu Auction).
     * @param action  Hành động quản trị ({@link AdminAction}).
     */
    public void manageAuction(Object auction, AdminAction action) { // Quản lý một phiên đấu giá
        // Kiểm tra đầu vào
        if (auction == null) { // Nếu phiên đấu giá null
            System.out.println("[ADMIN] Lỗi: Phiên đấu giá không tồn tại!"); // In lỗi
            return; // Thoát sớm
        }
        if (action == null) { // Nếu hành động null
            System.out.println("[ADMIN] Lỗi: Hành động không hợp lệ!"); // In lỗi
            return; // Thoát sớm
        }

        // TODO: Ép kiểu và gọi method tương ứng khi có Auction:
        // Auction auc = (Auction) auction;
        // switch (action) {
        //     case ACTIVATE   → auc.start()
        //     case DEACTIVATE → auc.cancel()
        //     case VIEW       → auc.printInfo()
        // }

        System.out.println("[ADMIN] Thực hiện hành động " + action + " trên phiên đấu giá."); // Thông báo tạm
        markUpdated(); // Đánh dấu Admin đã thực hiện thao tác
    }

    /**
     * Xem thống kê tổng quan của toàn bộ hệ thống.
     *
     * <p>Bao gồm: tổng số người dùng, tổng số phiên đấu giá, tổng giao dịch, v.v.
     * Dữ liệu được lấy từ {@code AuctionManager} (Singleton).</p>
     *
     * <p>TODO: Tích hợp với {@code AuctionManager.getInstance()} để lấy số liệu thực.</p>
     */
    public void viewSystemStats() { // Xem thống kê hệ thống
        System.out.println("====== THỐNG KÊ HỆ THỐNG ======"); // In tiêu đề
        // TODO: Gọi AuctionManager.getInstance() để lấy số liệu thực tế:
        // AuctionManager manager = AuctionManager.getInstance();
        // System.out.println("Tổng người dùng  : " + manager.getUserCount());
        // System.out.println("Phiên đấu giá    : " + manager.getAuctionCount());
        // System.out.println("Đang hoạt động   : " + manager.getActiveAuctions().size());
        System.out.println("(Chức năng đang phát triển - cần tích hợp AuctionManager)"); // Placeholder
        System.out.println("================================"); // Kết thúc
    }

    /**
     * Thêm một quyền hạn vào danh sách quyền của Admin.
     *
     * @param permission Tên quyền, ví dụ: {@code "BAN_USER"}, {@code "VIEW_REPORTS"}.
     */
    public void addPermission(String permission) { // Thêm quyền cho Admin
        if (permission == null || permission.isBlank()) { // Nếu quyền null hoặc rỗng
            System.out.println("[ADMIN] Lỗi: Tên quyền không hợp lệ!"); // In lỗi
            return; // Thoát sớm
        }
        if (!permissions.contains(permission)) { // Chỉ thêm nếu chưa có (tránh trùng lặp)
            permissions.add(permission); // Thêm quyền vào danh sách
            markUpdated();               // Đánh dấu đã thay đổi
            System.out.println("[ADMIN] Đã cấp quyền: " + permission); // Thông báo
        } else { // Nếu đã có quyền này rồi
            System.out.println("[ADMIN] Quyền đã tồn tại: " + permission); // Thông báo
        }
    }

    /**
     * Kiểm tra Admin có quyền hạn cụ thể không.
     *
     * @param permission Tên quyền cần kiểm tra.
     * @return {@code true} nếu Admin có quyền đó, {@code false} nếu không.
     */
    public boolean hasPermission(String permission) { // Kiểm tra quyền hạn
        return permissions.contains(permission); // Trả về true nếu danh sách chứa quyền này
    }

    // =========================================================
    // OVERRIDE ABSTRACT METHOD
    // =========================================================

    /**
     * In thông tin của Admin ra console.
     *
     * <p>Override phương thức abstract {@code printInfo()} từ {@link Entity}/{@link User}.
     * Hiển thị các quyền hạn đặc biệt của Admin.</p>
     */
    @Override // Ghi đè printInfo() từ Entity (thông qua User)
    public void printInfo() { // Cài đặt cụ thể cho Admin
        System.out.println("====== THÔNG TIN ADMIN ======"); // In tiêu đề
        System.out.println("ID         : " + id);            // In ID từ Entity
        System.out.println("Username   : " + username);      // In username từ User
        System.out.println("Email      : " + email);         // In email từ User
        System.out.println("Họ tên     : " + fullName);      // In họ tên từ User
        System.out.println("Quyền hạn  : " + permissions);   // In danh sách quyền
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không")); // In trạng thái
        System.out.println("============================="); // Kết thúc
    }

    // =========================================================
    // GETTERS
    // =========================================================

    /**
     * Lấy danh sách quyền hạn của Admin (danh sách chỉ đọc).
     *
     * <p>Trả về {@code unmodifiableList} để bên ngoài không thể sửa trực tiếp.
     * Dùng {@link #addPermission} để thêm quyền.</p>
     *
     * @return Danh sách String quyền hạn, không thể sửa đổi.
     */
    public List<String> getPermissions() { // Getter cho danh sách quyền (chỉ đọc)
        return Collections.unmodifiableList(permissions); // Bảo vệ danh sách nội bộ
    }

    /**
     * Trả về biểu diễn chuỗi của Admin, tiện cho debug.
     *
     * @return Chuỗi dạng {@code "Admin{id='...', username='...', permissions=[...]}"}
     */
    @Override // Override toString() từ Object
    public String toString() { // Biểu diễn chuỗi
        return "Admin{" +                           // Bắt đầu chuỗi
                "id='" + id + '\'' +                // Thêm id
                ", username='" + username + '\'' +  // Thêm username
                ", permissions=" + permissions +    // Thêm danh sách quyền
                '}'; // Kết thúc
    }
}