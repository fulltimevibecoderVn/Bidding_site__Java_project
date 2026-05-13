package com.bidvault.USER_HIERACHY; // Khai báo package chứa các lớp thực thể

import com.bidvault.abstract_base_cases.Entity;
import com.bidvault.EXCEPTIONS.AuthenticationException; // Import exception tự định nghĩa cho lỗi xác thực

/**
 * Lớp trừu tượng User - đại diện cho người dùng trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Entity} để tái sử dụng id, createdAt, updatedAt.
 * Đây là lớp trung gian giữa Entity và các vai trò cụ thể:</p>
 * <pre>
 *   Entity (abstract)
 *     └─ User (abstract)
 *           ├─ Bidder
 *           ├─ Seller
 *           └─ Admin
 * </pre>
 *
 * <p>Lớp User áp dụng <b>Encapsulation</b>: các thuộc tính nhạy cảm như
 * {@code password} được giữ {@code protected} và không có getter công khai.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Bidder
 * @see Seller
 * @see Admin
 */
public abstract class User extends Entity { // User kế thừa Entity, abstract vì không thể có "User chung chung"

    // FIELDS (Thuộc tính) - áp dụng Encapsulation
    /**
     * Tên đăng nhập duy nhất của người dùng.
     * Dùng để xác định danh tính khi đăng nhập.
     */
    protected String username; // Tên đăng nhập (unique trong hệ thống)

    /**
     * Mật khẩu đã được băm (hashed) của người dùng.
     *
     * <p><b>Lưu ý bảo mật:</b> Trong hệ thống thực tế, KHÔNG lưu mật khẩu dạng plaintext.
     * Nên dùng bcrypt hoặc SHA-256 để băm. Trong bài tập này có thể đơn giản hóa.</p>
     */
    protected String password; // Mật khẩu (nên được hash trong thực tế)

    /**
     * Địa chỉ email của người dùng.
     * Dùng để liên lạc và xác minh tài khoản.
     */
    protected String email; // Địa chỉ email người dùng

    /**
     * Họ và tên đầy đủ của người dùng.
     * Dùng để hiển thị trên giao diện thay vì username.
     */
    protected String fullName; // Họ tên đầy đủ

    /**
     * Vai trò của người dùng trong hệ thống ({@link UserRole}).
     * Xác định quyền hạn: BIDDER / SELLER / ADMIN.
     */
    protected UserRole role; // Vai trò (enum): BIDDER, SELLER hoặc ADMIN

    /**
     * Trạng thái đăng nhập hiện tại.
     * {@code true} nếu người dùng đang trong phiên đăng nhập hợp lệ.
     */
    protected boolean loggedIn; // true nếu người dùng đang đăng nhập


    // CONSTRUCTORS


    /**

     * <p>Được gọi từ lớp con qua {@code super(id, username, password, role)}.</p>
     *
     * @param id       Mã định danh duy nhất (UUID). Nếu null sẽ tự sinh.
     * @param username Tên đăng nhập. Không được null hoặc rỗng.
     * @param password Mật khẩu. Không được null hoặc rỗng.
     * @param role     Vai trò người dùng ({@link UserRole}).
     * @throws IllegalArgumentException nếu username hoặc password null/rỗng.
     */
    public User(String id, String username, String password, UserRole role) { // Constructor chính của User
        super(id); // Gọi constructor của Entity để khởi tạo id, createdAt, updatedAt

        // Kiểm tra đầu vào: username và password không được để trống
        if (username == null || username.isBlank()) { // Nếu username null hoặc chỉ có khoảng trắng
            throw new IllegalArgumentException("Username không được để trống!"); // Ném lỗi ngay lập tức
        }
        if (password == null || password.isBlank()) { // Nếu password null hoặc chỉ có khoảng trắng
            throw new IllegalArgumentException("Password không được để trống!"); // Ném lỗi
        }

        this.username = username; // Gán tên đăng nhập
        this.password = password; // Gán mật khẩu (trong thực tế nên hash ở đây)
        this.role = role;         // Gán vai trò người dùng
        this.loggedIn = false;    // Mặc định chưa đăng nhập khi vừa tạo tài khoản
    }

    /**
     * Constructor rút gọn: tạo User không cần truyền id (tự sinh UUID).
     *
     * @param username Tên đăng nhập.
     * @param password Mật khẩu.
     * @param role     Vai trò người dùng.
     */
    public User(String username, String password, UserRole role) { // Constructor rút gọn không cần id
        this(null, username, password, role); // Gọi constructor đầy đủ, id=null → Entity tự sinh UUID
    }

    // =========================================================
    // BUSINESS METHODS (Nghiệp vụ)
    /**
     * Thực hiện đăng nhập: kiểm tra username và password có khớp không.
     *
     * <p>Phương thức so sánh thông tin đầu vào với dữ liệu đang lưu trong object.
     * Trong hệ thống thực tế, việc này thường do Server xử lý, không phải Client.</p>
     *
     * @param inputUsername Tên đăng nhập do người dùng nhập.
     * @param inputPassword Mật khẩu do người dùng nhập.
     * @return {@code true} nếu đăng nhập thành công, {@code false} nếu sai.
     * @throws AuthenticationException nếu tài khoản đang bị khóa (mở rộng sau).
     */
    public boolean login(String inputUsername, String inputPassword) throws AuthenticationException { // Phương thức đăng nhập
        // So sánh username và password đầu vào với dữ liệu lưu trong hệ thống
        if (this.username.equals(inputUsername) && this.password.equals(inputPassword)) { // Nếu cả hai khớp
            this.loggedIn = true;  // Đánh dấu trạng thái đã đăng nhập
            markUpdated();         // Cập nhật thời gian sửa đổi (kế thừa từ Entity)
            System.out.println("[LOGIN] Đăng nhập thành công: " + username); // In thông báo ra console
            return true; // Trả về true: đăng nhập thành công
        }
        System.out.println("[LOGIN] Sai username hoặc password!"); // In thông báo lỗi
        return false; // Trả về false: đăng nhập thất bại
    }

    /**
     * Thực hiện đăng xuất: đặt trạng thái {@code loggedIn} về {@code false}.
     *
     * <p>Sau khi logout, người dùng phải đăng nhập lại để tiếp tục sử dụng hệ thống.</p>
     */
    public void logout() { // Phương thức đăng xuất
        this.loggedIn = false;  // Đặt lại trạng thái đăng nhập về false
        markUpdated();          // Cập nhật thời gian sửa đổi
        System.out.println("[LOGOUT] Người dùng " + username + " đã đăng xuất."); // In thông báo
    }

    // ABSTRACT METHOD

    /**
     * In thông tin chi tiết của người dùng.
     *
     * <p>Mỗi lớp con (Bidder, Seller, Admin) sẽ override để in thông tin
     * phù hợp với vai trò của mình.</p>
     */
    @Override // Đây là implementation của phương thức abstract từ Entity
    public abstract void printInfo(); // Vẫn abstract: bắt buộc Bidder/Seller/Admin phải cài đặt

    // GETTERS & SETTERS
    /**
     * Lấy tên đăng nhập của người dùng.
     *
     * @return Chuỗi username, không bao giờ null.
     */
    public String getUsername() { // Getter cho username
        return username; // Trả về tên đăng nhập
    }

    /**
     * Lấy địa chỉ email.
     *
     * @return Email hoặc {@code null} nếu chưa được cài đặt.
     */
    public String getEmail() { // Getter cho email
        return email; // Trả về địa chỉ email
    }

    /** Lấy mật khẩu đã hash — CHỈ dùng nội bộ xác thực */
    public String getHashedPassword() { return password; }


    protected boolean banned = false;

    /** Kiểm tra tài khoản có bị khóa không */
    public boolean isBanned() { return banned; }

    /** Admin khóa/mở khóa tài khoản */
    public void setBanned(boolean banned) { this.banned = banned; }


    /**
     * Cập nhật địa chỉ email.
     *
     * <p>Tự động gọi {@code markUpdated()} để ghi nhận thời điểm thay đổi.</p>
     *
     * @param email Email mới. Nên được validate trước khi gọi phương thức này.
     */
    public void setEmail(String email) { // Setter cho email
        this.email = email; // Cập nhật địa chỉ email mới
        markUpdated();      // Đánh dấu đối tượng đã được cập nhật
    }

    /**
     * Lấy họ tên đầy đủ của người dùng.
     *
     * @return Họ tên hoặc {@code null} nếu chưa được cài đặt.
     */
    public String getFullName() { // Getter cho fullName
        return fullName; // Trả về họ tên đầy đủ
    }

    /**
     * Cập nhật họ tên đầy đủ.
     *
     * @param fullName Họ tên mới.
     */
    public void setFullName(String fullName) { // Setter cho fullName
        this.fullName = fullName; // Cập nhật họ tên mới
        markUpdated();            // Đánh dấu đã cập nhật
    }

    /**
     * Lấy vai trò của người dùng.
     *
     * @return {@link UserRole}: BIDDER, SELLER hoặc ADMIN.
     */
    public UserRole getRole() { // Getter cho role
        return role; // Trả về vai trò người dùng
    }

    /**
     * Kiểm tra người dùng có đang đăng nhập không.
     *
     * @return {@code true} nếu đang trong phiên đăng nhập hợp lệ.
     */
    public boolean isLoggedIn() { // Getter cho trạng thái đăng nhập
        return loggedIn; // Trả về true nếu đang đăng nhập
    }

    /**
     * Trả về biểu diễn chuỗi của User, tiện cho debug.
     *
     * @return Chuỗi dạng {@code "User{id='...', username='...', role=BIDDER}"}
     */
    @Override // Override toString() của Object (thông qua Entity)
    public String toString() { // Phương thức biểu diễn chuỗi
        return "User{" +                       // Bắt đầu chuỗi
                "id='" + id + '\'' +           // Thêm id
                ", username='" + username + '\'' + // Thêm username
                ", role=" + role +             // Thêm vai trò
                '}'; // Kết thúc chuỗi
    }
}