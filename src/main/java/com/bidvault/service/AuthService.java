package com.bidvault.service;

import com.bidvault.repository.DatabaseManager;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;

public class AuthService {

    // Service xác thực dùng chung cho client và controller.
    private static volatile AuthService instance;

    private final UserRepository userRepository;

    private AuthService() {
        userRepository = new UserRepository();
    }

    public static AuthService getInstance() {
        if (instance == null) {
            synchronized (AuthService.class) {
                if (instance == null) {
                    instance = new AuthService();
                }
            }
        }
        return instance;
    }

    public User login(String username, String password, UserRole role) {

        User user = userRepository.findByUsername(username);

        if (user == null) {
            throw new RuntimeException("Tài khoản không tồn tại");
        }

        // Mật khẩu trong DB đang được lưu ở dạng hash.
        String inputHashed = DatabaseManager.hashPassword(password);
        if (!inputHashed.equals(user.getHashedPassword())) {
            throw new RuntimeException("Sai mật khẩu");
        }

        return user;
    }

    public void register(String firstName, String lastName, String email,
                         String username, String password, UserRole role,
                         String phone, String city) {

        if (userRepository.existsByUsername(username)) {
            throw new RuntimeException("Tên đăng nhập đã tồn tại");
        }

        // UI tách họ/tên, DB lưu chung fullName.
        String fullName = firstName.trim() + " " + lastName.trim();

        User created = userRepository.register(username, password, email, fullName, role);

        if (created == null) {

            throw new RuntimeException("Đăng ký thất bại. Vui lòng thử lại.");
        }

    }
}
