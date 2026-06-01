package com.bidvault.domain.user;

import com.bidvault.domain.base.Entity;
import com.bidvault.exception.AuthenticationException;

/**
 * Lớp trừu tượng User — đại diện cho người dùng trong hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance (Kế thừa):</b> Kế thừa từ {@link Entity} để có sẵn
 * id, createdAt, updatedAt. Lại là lớp cha cho Bidder, Seller, Admin.</p>
 *
 * <p><b>OOP — Abstraction (Trừu tượng):</b> Khai báo abstract, không thể new User()
 * trực tiếp, chỉ tạo được qua lớp con cụ thể.</p>
 *
 * @see Bidder
 * @see Seller
 * @see Admin
 */
public abstract class User extends Entity {

    // ── Các trường thông tin cơ bản của người dùng ───────────────────────────

    /** Tên đăng nhập — duy nhất trong hệ thống, không được rỗng. */
    protected String username;

    /**
     * Mật khẩu đã được hash SHA-256 (không lưu plaintext).
     * Được gán từ DatabaseManager.hashPassword() trước khi lưu vào DB.
     */
    protected String password;

    /** Địa chỉ email của người dùng — có thể null nếu chưa cập nhật. */
    protected String email;

    /** Họ và tên đầy đủ — hiển thị trên giao diện thay vì username. */
    protected String fullName;

    /**
     * Vai trò của người dùng: BIDDER / SELLER / ADMIN.
     * Quyết định giao diện nào được load sau khi đăng nhập.
     */
    protected UserRole role;

    /** Trạng thái đăng nhập hiện tại — true nếu đang trong phiên làm việc. */
    protected boolean loggedIn;

    /**
     * Trạng thái bị khóa tài khoản — Admin có thể ban/unban Bidder, Seller.
     * Mặc định false (chưa bị khóa).
     */
    protected boolean banned = false;

    /**
     * Constructor đầy đủ — dùng khi tái tạo User từ database (có sẵn ID).
     *
     * @param id       UUID của User trong DB — nếu null thì tự sinh mới
     * @param username Tên đăng nhập — không được null hay rỗng
     * @param password Mật khẩu (đã hash) — không được null hay rỗng
     * @param role     Vai trò của User trong hệ thống
     * @throws IllegalArgumentException nếu username hoặc password rỗng
     */
    public User(String id, String username, String password, UserRole role) {
        super(id); // Gọi Entity(id) để khởi tạo id, createdAt, updatedAt

        // Kiểm tra username hợp lệ — bắt lỗi sớm thay vì để NullPointerException sau
        if (username == null || username.isBlank())
            throw new IllegalArgumentException("Username không được để trống!");

        // Kiểm tra password hợp lệ
        if (password == null || password.isBlank())
            throw new IllegalArgumentException("Password không được để trống!");

        this.username  = username;
        this.password  = password;
        this.role      = role;
        this.loggedIn  = false; // Mặc định chưa đăng nhập khi mới tạo
    }

    /**
     * Constructor rút gọn — dùng khi tạo User mới (chưa có ID từ DB).
     * Tự sinh UUID mới thông qua {@code Entity(null)}.
     */
    public User(String username, String password, UserRole role) {
        this(null, username, password, role); // Truyền null → Entity sẽ tự sinh UUID
    }

    /**
     * Đăng nhập: kiểm tra username + password khớp với dữ liệu hiện tại.
     *
     * <p><b>Lưu ý:</b> Trong thực tế hệ thống này dùng AuthService.login() kết hợp
     * DatabaseManager.hashPassword() để so sánh — phương thức này chủ yếu phục vụ
     * test unit hoặc login local (không qua DB).</p>
     *
     * @param inputUsername Tên đăng nhập người dùng nhập vào
     * @param inputPassword Mật khẩu người dùng nhập vào (đã hash hoặc plain tùy ngữ cảnh)
     * @return true nếu đăng nhập thành công
     * @throws AuthenticationException nếu không khớp (chưa dùng, để dành mở rộng)
     */
    public boolean login(String inputUsername, String inputPassword) throws AuthenticationException {
        // So sánh cả username và password với dữ liệu của object này
        if (this.username.equals(inputUsername) && this.password.equals(inputPassword)) {
            this.loggedIn = true;    // Đánh dấu đã đăng nhập
            markUpdated();           // Cập nhật updatedAt
            System.out.println("[LOGIN] Đăng nhập thành công: " + username);
            return true;
        }
        // Không khớp → không đăng nhập, trả false (không throw exception ở đây)
        System.out.println("[LOGIN] Sai username hoặc password!");
        return false;
    }

    /**
     * Đăng xuất: hủy trạng thái đăng nhập.
     * Được gọi khi người dùng nhấn nút Logout trên giao diện,
     * hoặc khi Admin khóa tài khoản (AdminAction.DEACTIVATE).
     */
    public void logout() {
        this.loggedIn = false; // Đặt lại trạng thái chưa đăng nhập
        markUpdated();         // Ghi nhận thời điểm đăng xuất
        System.out.println("[LOGOUT] Người dùng " + username + " đã đăng xuất.");
    }

    /**
     * Phương thức trừu tượng in thông tin chi tiết ra console.
     * Mỗi lớp con (Bidder, Seller, Admin) sẽ override để in đúng thông tin riêng.
     * Đây là ví dụ của <b>OOP — Polymorphism</b>.
     */
    @Override
    public abstract void printInfo();

    // ── Getters và Setters ──────────────────────────────────────────────────

    /** @return Tên đăng nhập của người dùng. */
    public String getUsername() { return username; }

    /** @return Địa chỉ email, có thể null nếu chưa cập nhật. */
    public String getEmail() { return email; }

    /** Cập nhật email và ghi nhận thời gian thay đổi. */
    public void setEmail(String email) { this.email = email; markUpdated(); }

    /** @return Họ tên đầy đủ để hiển thị trên giao diện. */
    public String getFullName() { return fullName; }

    /** Cập nhật họ tên và ghi nhận thời gian thay đổi. */
    public void setFullName(String fullName) { this.fullName = fullName; markUpdated(); }

    /** @return Vai trò: BIDDER / SELLER / ADMIN. */
    public UserRole getRole() { return role; }

    /** @return true nếu người dùng đang trong phiên đăng nhập. */
    public boolean isLoggedIn() { return loggedIn; }

    /**
     * @return Mật khẩu đã hash — dùng để so sánh trong AuthService, không hiển thị UI.
     */
    public String getHashedPassword() { return password; }

    /** @return true nếu tài khoản bị Admin khóa. */
    public boolean isBanned() { return banned; }

    /** Đặt trạng thái ban/unban — chỉ Admin mới có quyền gọi. */
    public void setBanned(boolean banned) { this.banned = banned; }

    /** @return Chuỗi tóm tắt User{id, username, role}. */
    @Override
    public String toString() {
        return "User{id='" + id + "', username='" + username + "', role=" + role + '}';
    }
}
