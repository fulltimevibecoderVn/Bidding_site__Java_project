package com.bidvault.dto;

/**
 * UserDTO (Data Transfer Object) — đóng gói thông tin người dùng để truyền giữa các tầng.
 *
 * <p>Controller và Service dùng {@code UserDTO} thay vì trực tiếp dùng
 * {@link com.bidvault.domain.user.User} để tách biệt tầng UI khỏi tầng domain.
 * Chỉ chứa các trường cần hiển thị — không chứa mật khẩu hay thông tin nhạy cảm.</p>
 */
public class UserDTO {

    private String id;
    private String username;
    private String email;
    private Role role;

    public UserDTO(String id, String username, String email, Role role) {
        this.id       = id;
        this.username = username;
        this.email    = email;
        this.role     = role;
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public String getFullName() { return username; }
}
