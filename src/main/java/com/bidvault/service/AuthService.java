package com.bidvault.service;

import com.bidvault.model.Role;
import com.bidvault.model.User;

/**
 * AuthService tạm thời dùng dữ liệu cứng (hardcode).
 * Sau này thay bằng gọi REST API / kết nối database.
 */
public class AuthService {

    // Singleton
    private static AuthService instance;
    public static AuthService getInstance() {
        if (instance == null) instance = new AuthService();
        return instance;
    }

    private AuthService() {}

    /**
     * Xác thực người dùng.
     * Ném Exception nếu sai thông tin.
     */
    public User login(String username, String password, Role role) throws Exception {
        // TODO: Thay bằng gọi API server thực tế
        // Tạm thời: kiểm tra tài khoản hardcode để test giao diện
        if (username.equals("admin") && password.equals("admin123") && role == Role.ADMIN) {
            return new User("1", "admin", "admin@bidvault.com", Role.ADMIN);
        }
        if (username.equals("bidder1") && password.equals("123456") && role == Role.BIDDER) {
            return new User("2", "bidder1", "bidder@bidvault.com", Role.BIDDER);
        }
        if (username.equals("seller1") && password.equals("123456") && role == Role.SELLER) {
            return new User("3", "seller1", "seller@bidvault.com", Role.SELLER);
        }

        // Sai thông tin
        throw new Exception("Sai tên đăng nhập hoặc mật khẩu. Vui lòng thử lại.");
    }
    public void register(String firstName,
                         String lastName,
                         String email,
                         String username,
                         String password,
                         Role role,
                         String phone,
                         String city) throws Exception {

        // kiểm tra dữ liệu mẫu
        if (username.equalsIgnoreCase("admin") ||
                username.equalsIgnoreCase("bidder1") ||
                username.equalsIgnoreCase("seller1")) {

            throw new Exception("Tên đăng nhập đã tồn tại.");
        }

        if (email.equalsIgnoreCase("admin@bidvault.com")) {
            throw new Exception("Email đã được sử dụng.");
        }

        // Giả lập đăng ký thành công
        System.out.println("Đăng ký thành công:");
        System.out.println(firstName + " " + lastName);
        System.out.println(email);
        System.out.println(username);
        System.out.println(role);
    }
}