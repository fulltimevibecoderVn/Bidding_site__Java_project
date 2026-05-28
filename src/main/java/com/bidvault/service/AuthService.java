package com.bidvault.service;

import com.bidvault.repository.DatabaseManager;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;

/**
 * Dịch vụ xác thực người dùng: đăng nhập và đăng ký tài khoản.
 *
 * <p>Sử dụng pattern Singleton với Double-Checked Locking để đảm bảo
 * thread-safety trong môi trường đa luồng. Mật khẩu được xác thực
 * bằng hash SHA-256 nhất quán với {@link DatabaseManager}.</p>
 */
public class AuthService {

    /**
     * Instance duy nhất của Singleton; {@code volatile} bắt buộc cho Double-Checked Locking.
     */
    private static volatile AuthService instance;

    /** Repository thao tác với bảng users. */
    private final UserRepository userRepository;

    /** Khởi tạo AuthService, tạo UserRepository. */
    private AuthService() {
        userRepository = new UserRepository();
    }

    /**
     * Trả về instance duy nhất của {@code AuthService} theo pattern Singleton.
     *
     * @return instance singleton
     */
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

    /**
     * Xác thực đăng nhập bằng cách so sánh hash SHA-256 của mật khẩu đầu vào
     * với hash lưu trong DB.
     *
     * @param username tên đăng nhập
     * @param password mật khẩu plain text
     * @param role     role mong muốn (hiện chưa dùng để filter, chỉ để tham khảo)
     * @return {@link User} đã xác thực
     * @throws RuntimeException nếu tài khoản không tồn tại hoặc mật khẩu sai
     */
    public User login(String username, String password, UserRole role) {
        User user = userRepository.findByUsername(username);

        if (user == null) {
            throw new RuntimeException("Tài khoản không tồn tại");
        }

        String inputHashed = DatabaseManager.hashPassword(password);
        if (!inputHashed.equals(user.getHashedPassword())) {
            throw new RuntimeException("Sai mật khẩu");
        }

        return user;
    }

    /**
     * Đăng ký tài khoản mới với thông tin cơ bản.
     *
     * @param firstName họ
     * @param lastName  tên
     * @param email     địa chỉ email
     * @param username  tên đăng nhập mong muốn
     * @param password  mật khẩu plain text
     * @param role      vai trò tài khoản
     * @param phone     số điện thoại (chưa lưu vào DB, giữ để mở rộng sau)
     * @param city      thành phố (chưa lưu vào DB, giữ để mở rộng sau)
     * @throws RuntimeException nếu username đã tồn tại hoặc đăng ký thất bại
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
