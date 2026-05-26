package com.bidvault.USER_HIERACHY;

import com.bidvault.abstract_base_cases.Entity;
import com.bidvault.EXCEPTIONS.AuthenticationException;

/**
 * Lớp trừu tượng User — đại diện cho người dùng trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Entity} để tái sử dụng id, createdAt, updatedAt.
 * Là lớp trung gian giữa Entity và các vai trò cụ thể:</p>
 * <pre>
 *   Entity (abstract)
 *     └─ User (abstract)
 *           ├─ Bidder
 *           ├─ Seller
 *           └─ Admin
 * </pre>
 *
 * <p><b>Áp dụng Encapsulation:</b> Thuộc tính nhạy cảm như {@code password}
 * được giữ {@code protected} — bên ngoài chỉ truy cập qua getter/setter.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Bidder
 * @see Seller
 * @see Admin
 */
public abstract class User extends Entity {

    /** Tên đăng nhập duy nhất của người dùng trong hệ thống. */
    protected String username;

    /**
     * Mật khẩu đã được băm (SHA-256) của người dùng.
     * <b>KHÔNG bao giờ</b> lưu hoặc so sánh mật khẩu dạng plaintext.
     */
    protected String password;

    /** Địa chỉ email của người dùng, dùng để liên lạc và xác minh. */
    protected String email;

    /** Họ và tên đầy đủ, hiển thị trên giao diện thay vì username. */
    protected String fullName;

    /** Vai trò của người dùng — xác định quyền hạn trong hệ thống. */
    protected UserRole role;

    /** Trạng thái đăng nhập hiện tại. {@code true} nếu đang trong phiên hợp lệ. */
    protected boolean loggedIn;

    /** Trạng thái khóa tài khoản. {@code true} nếu Admin đã khóa tài khoản này. */
    protected boolean banned = false;

    /**
     * Tạo User với đầy đủ thông tin.
     * Được gọi từ lớp con qua {@code super(id, username, password, role)}.
     *
     * @param id       Mã định danh duy nhất. Nếu null sẽ tự sinh UUID.
     * @param username Tên đăng nhập — không được null hoặc rỗng.
     * @param password Mật khẩu (đã hash) — không được null hoặc rỗng.
     * @param role     Vai trò người dùng ({@link UserRole}).
     * @throws IllegalArgumentException nếu username hoặc password null/rỗng.
     */
    public User(String id, String username, String password, UserRole role) {
        super(id);
        if (username == null || username.isBlank())
            throw new IllegalArgumentException("Username không được để trống!");
        if (password == null || password.isBlank())
            throw new IllegalArgumentException("Password không được để trống!");
        this.username  = username;
        this.password  = password;
        this.role      = role;
        this.loggedIn  = false;
    }

    /**
     * Tạo User không cần truyền id (tự sinh UUID).
     *
     * @param username Tên đăng nhập.
     * @param password Mật khẩu.
     * @param role     Vai trò người dùng.
     */
    public User(String username, String password, UserRole role) {
        this(null, username, password, role);
    }

    /**
     * Thực hiện đăng nhập: kiểm tra username và password có khớp không.
     *
     * @param inputUsername Tên đăng nhập do người dùng nhập.
     * @param inputPassword Mật khẩu do người dùng nhập.
     * @return {@code true} nếu đăng nhập thành công.
     * @throws AuthenticationException nếu tài khoản bị khóa (mở rộng sau).
     */
    public boolean login(String inputUsername, String inputPassword) throws AuthenticationException {
        if (this.username.equals(inputUsername) && this.password.equals(inputPassword)) {
            this.loggedIn = true;
            markUpdated();
            System.out.println("[LOGIN] Đăng nhập thành công: " + username);
            return true;
        }
        System.out.println("[LOGIN] Sai username hoặc password!");
        return false;
    }

    /**
     * Thực hiện đăng xuất: đặt trạng thái {@code loggedIn} về {@code false}.
     */
    public void logout() {
        this.loggedIn = false;
        markUpdated();
        System.out.println("[LOGOUT] Người dùng " + username + " đã đăng xuất.");
    }

    /**
     * In thông tin chi tiết của người dùng ra console.
     * Lớp con (Bidder, Seller, Admin) override để in thêm thông tin đặc thù.
     */
    @Override
    public abstract void printInfo();

    /** @return Tên đăng nhập, không bao giờ null. */
    public String getUsername() { return username; }

    /** @return Địa chỉ email, hoặc {@code null} nếu chưa được cài đặt. */
    public String getEmail() { return email; }

    /**
     * Cập nhật địa chỉ email.
     * @param email Email mới.
     */
    public void setEmail(String email) { this.email = email; markUpdated(); }

    /** @return Họ tên đầy đủ, hoặc {@code null} nếu chưa được cài đặt. */
    public String getFullName() { return fullName; }

    /**
     * Cập nhật họ tên đầy đủ.
     * @param fullName Họ tên mới.
     */
    public void setFullName(String fullName) { this.fullName = fullName; markUpdated(); }

    /** @return Vai trò: {@link UserRole#BIDDER}, {@link UserRole#SELLER} hoặc {@link UserRole#ADMIN}. */
    public UserRole getRole() { return role; }

    /** @return {@code true} nếu người dùng đang trong phiên đăng nhập hợp lệ. */
    public boolean isLoggedIn() { return loggedIn; }

    /**
     * Lấy mật khẩu đã hash — CHỈ dùng nội bộ để xác thực, không hiển thị ra UI.
     *
     * @return Chuỗi hash SHA-256 của mật khẩu.
     */
    public String getHashedPassword() { return password; }

    /** @return {@code true} nếu tài khoản đang bị Admin khóa. */
    public boolean isBanned() { return banned; }

    /**
     * Admin khóa hoặc mở khóa tài khoản.
     * @param banned {@code true} để khóa, {@code false} để mở khóa.
     */
    public void setBanned(boolean banned) { this.banned = banned; }

    /** @return Chuỗi dạng {@code "User{id='...', username='...', role=BIDDER}"}. */
    @Override
    public String toString() {
        return "User{id='" + id + "', username='" + username + "', role=" + role + '}';
    }
}
