package com.bidvault.domain.user;

import com.bidvault.domain.base.Entity;
import com.bidvault.exception.AuthenticationException;

/**
 * Lớp trừu tượng User — đại diện cho người dùng trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Bidder
 * @see Seller
 * @see Admin
 */
public abstract class User extends Entity {

    protected String username;
    protected String password;
    protected String email;
    protected String fullName;
    protected UserRole role;
    protected boolean loggedIn;
    protected boolean banned = false;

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

    public User(String username, String password, UserRole role) {
        this(null, username, password, role);
    }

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

    public void logout() {
        this.loggedIn = false;
        markUpdated();
        System.out.println("[LOGOUT] Người dùng " + username + " đã đăng xuất.");
    }

    @Override
    public abstract void printInfo();

    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; markUpdated(); }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; markUpdated(); }
    public UserRole getRole() { return role; }
    public boolean isLoggedIn() { return loggedIn; }
    public String getHashedPassword() { return password; }
    public boolean isBanned() { return banned; }
    public void setBanned(boolean banned) { this.banned = banned; }

    @Override
    public String toString() {
        return "User{id='" + id + "', username='" + username + "', role=" + role + '}';
    }
}
