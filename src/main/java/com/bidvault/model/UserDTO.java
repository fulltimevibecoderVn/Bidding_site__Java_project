package com.bidvault.model;

/**
 * UserDTO (Data Transfer Object) — đóng gói thông tin người dùng để truyền giữa các tầng.
 *
 * <p>Controller và Service dùng {@code UserDTO} thay vì trực tiếp dùng
 * {@link com.bidvault.USER_HIERACHY.User} để tách biệt tầng UI khỏi tầng domain.
 * Chỉ chứa các trường cần hiển thị — không chứa mật khẩu hay thông tin nhạy cảm.</p>
 */
public class UserDTO {

    /** ID duy nhất của người dùng trong database. */
    private String id;

    /** Tên đăng nhập, dùng để nhận diện và hiển thị trên giao diện. */
    private String username;

    /** Địa chỉ email của người dùng. */
    private String email;

    /** Vai trò của người dùng trong hệ thống ({@link Role}). */
    private Role role;

    /**
     * Tạo một UserDTO với đầy đủ thông tin.
     *
     * @param id       ID người dùng từ database
     * @param username Tên đăng nhập
     * @param email    Địa chỉ email
     * @param role     Vai trò: {@link Role#BIDDER}, {@link Role#SELLER} hoặc {@link Role#ADMIN}
     */
    public UserDTO(String id, String username, String email, Role role) {
        this.id       = id;
        this.username = username;
        this.email    = email;
        this.role     = role;
    }

    /** @return ID người dùng từ database. */
    public String getId() { return id; }

    /** @return Tên đăng nhập. */
    public String getUsername() { return username; }

    /** @return Địa chỉ email. */
    public String getEmail() { return email; }

    /** @return Vai trò của người dùng ({@link Role}). */
    public Role getRole() { return role; }

    /**
     * Trả về tên hiển thị của người dùng.
     * Hiện tại trả về {@code username}; có thể mở rộng sau để trả về {@code fullName}.
     *
     * @return Tên hiển thị (bằng username).
     */
    public String getFullName() { return username; }
}
