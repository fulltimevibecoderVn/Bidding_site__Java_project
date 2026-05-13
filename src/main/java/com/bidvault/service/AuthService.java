package com.bidvault.service;

import com.bidvault.DATA.DatabaseManager;
import com.bidvault.DATA.UserRepository;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;

public class AuthService {

    private static AuthService instance;
    private final UserRepository userRepository;

    private AuthService() {
        userRepository = new UserRepository();
    }

    public static AuthService getInstance() {
        if (instance == null) {
            instance = new AuthService();
        }
        return instance;
    }

    /**
     * Đăng nhập — hash password bằng SHA-256 (nhất quán với DatabaseManager).
     */
    public User login(String username, String password, UserRole role) {
        // UserRepository.login() đã hash password nội bộ
        User user = userRepository.findByUsername(username);

        if (user == null) {
            throw new RuntimeException("Tài khoản không tồn tại");
        }
        if (user.getRole() != role) {
            throw new RuntimeException("Sai vai trò đăng nhập. Tài khoản này là: " + user.getRole());
        }

        // Verify password bằng SHA-256 (cùng cách DatabaseManager hash)
        String inputHashed = DatabaseManager.hashPassword(password);
        if (!inputHashed.equals(user.getHashedPassword())) {
            throw new RuntimeException("Sai mật khẩu");
        }

        return user;
    }

    /**
     * Đăng ký tài khoản mới.
     */
    public void register(String firstName, String lastName, String email,
                         String username, String password, UserRole role,
                         String phone, String city) {
        if (userRepository.existsByUsername(username)) {
            throw new RuntimeException("Tên đăng nhập đã tồn tại");
        }
        String fullName = firstName.trim() + " " + lastName.trim();
        User created = userRepository.register(username, password, email, fullName, role);
        if (created == null) {
            throw new RuntimeException("Đăng ký thất bại. Vui lòng thử lại.");
        }
    }
}
