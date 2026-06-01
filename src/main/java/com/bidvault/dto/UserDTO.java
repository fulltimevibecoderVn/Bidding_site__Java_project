package com.bidvault.dto;

/**
 * UserDTO (Data Transfer Object) — đóng gói thông tin người dùng để truyền giữa các tầng.
 *
 * <p>Controller và Service dùng {@code UserDTO} thay vì trực tiếp dùng
 * {@link com.bidvault.domain.user.User} để tách biệt tầng UI khỏi tầng domain.
 * Chỉ chứa các trường cần hiển thị — không chứa mật khẩu hay thông tin nhạy cảm.</p>
 *
 * <p><b>OOP — Encapsulation:</b> Tất cả fields là private, truy cập qua getter.
 * Không có setter vì DTO chỉ mang dữ liệu một chiều (từ domain lên UI).</p>
 */
public class UserDTO {

    /** Mã định danh duy nhất của người dùng (UUID). */
    private String id;

    /** Tên đăng nhập hiển thị trên UI — duy nhất trong hệ thống. */
    private String username;

    /** Địa chỉ email của người dùng — có thể null nếu chưa cập nhật. */
    private String email;

    /** Vai trò của người dùng trong hệ thống: BIDDER / SELLER / ADMIN. */
    private Role role;

    /**
     * Khởi tạo UserDTO với đầy đủ thông tin từ đối tượng domain User.
     *
     * @param id       UUID của người dùng — không được null
     * @param username Tên đăng nhập — không được null hay rỗng
     * @param email    Địa chỉ email — có thể null
     * @param role     Vai trò người dùng ({@link Role#BIDDER}, {@link Role#SELLER}, {@link Role#ADMIN})
     */
    public UserDTO(String id, String username, String email, Role role) {
        this.id       = id;       // Lưu UUID để Controller có thể tham chiếu khi cần
        this.username = username; // Lưu username để hiển thị trên bảng quản lý người dùng
        this.email    = email;    // Lưu email — có thể null nếu user chưa điền
        this.role     = role;     // Lưu vai trò để UI render badge phù hợp (màu sắc, nhãn)
    }

    /**
     * @return UUID của người dùng — dùng khi cần thực hiện thao tác trên user (ban, xóa...).
     */
    public String getId() { return id; }

    /**
     * @return Tên đăng nhập — hiển thị trong bảng danh sách người dùng.
     */
    public String getUsername() { return username; }

    /**
     * @return Địa chỉ email — hiển thị trong thông tin chi tiết người dùng.
     */
    public String getEmail() { return email; }

    /**
     * @return Vai trò của người dùng trong hệ thống đấu giá.
     */
    public Role getRole() { return role; }

    /**
     * Trả về tên hiển thị (full name alias) — hiện tại trả về username vì UserDTO
     * không lưu fullName riêng. Controller nên dùng {@code User.getFullName()} trực tiếp
     * nếu cần tên đầy đủ.
     *
     * @return Tên đăng nhập (dùng làm tên hiển thị tạm thời).
     */
    public String getFullName() { return username; } // Alias: username thay fullName trong DTO
}
