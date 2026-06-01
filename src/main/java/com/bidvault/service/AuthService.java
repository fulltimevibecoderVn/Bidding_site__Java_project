package com.bidvault.service;

import com.bidvault.repository.DatabaseManager;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;

/**
 * Dịch vụ xác thực người dùng: đăng nhập và đăng ký tài khoản.
 *
 * <p><b>Singleton Pattern với Double-Checked Locking:</b>
 * <ul>
 *   <li>{@code volatile instance} — đảm bảo các thread khác nhìn thấy giá trị mới nhất</li>
 *   <li>Kiểm tra null 2 lần: lần đầu không cần synchronized (nhanh),
 *       lần 2 bên trong synchronized (an toàn) → tránh race condition</li>
 * </ul>
 * </p>
 *
 * <p><b>Mục đích:</b> Tầng nghiệp vụ nằm giữa Controller và Repository.
 * LoginController gọi AuthService.login() thay vì gọi UserRepository trực tiếp.</p>
 *
 * <p><b>Bảo mật:</b> Password được hash SHA-256 trong UserRepository.login()
 * — AuthService không nhìn thấy plain text lưu trong DB.</p>
 */
public class AuthService {

    /**
     * Instance duy nhất của Singleton.
     * {@code volatile} bắt buộc cho Double-Checked Locking đúng đắn:
     * đảm bảo việc gán instance không bị CPU reorder (instruction reordering).
     */
    private static volatile AuthService instance;

    /**
     * Repository thao tác với bảng users trong DB.
     * AuthService không tự viết SQL — ủy thác hoàn toàn cho UserRepository.
     */
    private final UserRepository userRepository;

    /**
     * Constructor private — ngăn tạo AuthService từ bên ngoài (Singleton pattern).
     */
    private AuthService() {
        userRepository = new UserRepository(); // Kết nối DB qua DatabaseManager
    }

    /**
     * Trả về instance duy nhất của {@code AuthService} theo Double-Checked Locking.
     *
     * <p><b>Tại sao cần 2 lần kiểm tra null?</b>
     * <ul>
     *   <li>Lần 1 (ngoài synchronized): 99% trường hợp instance đã tồn tại,
     *       tránh overhead của synchronized lock không cần thiết</li>
     *   <li>Lần 2 (trong synchronized): xử lý trường hợp 2 thread cùng qua lần 1
     *       khi instance chưa tạo — chỉ 1 thread tạo được, thread kia thấy đã có rồi</li>
     * </ul>
     * </p>
     *
     * @return instance singleton đã được khởi tạo
     */
    public static AuthService getInstance() {
        if (instance == null) {                     // Lần 1: kiểm tra nhanh (không lock)
            synchronized (AuthService.class) {      // Lock cả class khi tạo lần đầu
                if (instance == null) {             // Lần 2: kiểm tra trong lock (an toàn)
                    instance = new AuthService();   // Chỉ 1 thread tạo được instance
                }
            }
        }
        return instance; // Trả về instance đã tạo sẵn
    }

    /**
     * Xác thực đăng nhập bằng cách tìm user theo username và so sánh password hash.
     *
     * <p><b>Luồng xử lý:</b>
     * <pre>
     *   1. Tìm user theo username trong DB (UserRepository.findByUsername)
     *   2. Nếu không tìm thấy → throw "Tài khoản không tồn tại"
     *   3. Hash inputPassword bằng SHA-256
     *   4. So sánh với hash đang lưu trong DB
     *   5. Nếu khớp → trả về User object; nếu không → throw "Sai mật khẩu"
     * </pre>
     * </p>
     *
     * <p><b>Lưu ý:</b> Tham số {@code role} hiện chưa dùng để lọc.
     * LoginController thử BIDDER → SELLER → ADMIN theo thứ tự.</p>
     *
     * @param username tên đăng nhập
     * @param password mật khẩu plain text (sẽ được hash để so sánh)
     * @param role     role mong muốn (chưa dùng để filter, giữ để mở rộng)
     * @return {@link User} đã xác thực (Bidder, Seller, hoặc Admin)
     * @throws RuntimeException nếu tài khoản không tồn tại hoặc mật khẩu sai
     */
    public User login(String username, String password, UserRole role) {
        // Bước 1: Tìm user theo username — không cần password ở bước này
        User user = userRepository.findByUsername(username);

        // Bước 2: Kiểm tra tài khoản có tồn tại không
        if (user == null) {
            throw new RuntimeException("Tài khoản không tồn tại");
        }

        // Bước 3+4: Hash input và so sánh với hash trong DB
        String inputHashed = DatabaseManager.hashPassword(password); // Hash SHA-256 của input
        if (!inputHashed.equals(user.getHashedPassword())) {         // So sánh 2 hash
            throw new RuntimeException("Sai mật khẩu");
        }

        // Bước 5: Mật khẩu đúng → trả về User object (Bidder/Seller/Admin tùy role trong DB)
        return user;
    }

    /**
     * Đăng ký tài khoản mới với thông tin cơ bản.
     *
     * <p><b>Luồng xử lý:</b>
     * <pre>
     *   1. Kiểm tra username chưa tồn tại (existsByUsername)
     *   2. Ghép họ + tên thành fullName
     *   3. Gọi UserRepository.register() để INSERT vào DB (password tự hash trong đó)
     *   4. Nếu thất bại → throw exception
     * </pre>
     * </p>
     *
     * @param firstName họ của người dùng
     * @param lastName  tên của người dùng
     * @param email     địa chỉ email
     * @param username  tên đăng nhập mong muốn — phải chưa tồn tại
     * @param password  mật khẩu plain text — sẽ được hash SHA-256
     * @param role      vai trò: BIDDER / SELLER (Admin không đăng ký tự)
     * @param phone     số điện thoại — chưa lưu vào DB, để dành mở rộng
     * @param city      thành phố — chưa lưu vào DB, để dành mở rộng
     * @throws RuntimeException nếu username đã tồn tại hoặc đăng ký thất bại vì lỗi DB
     */
    public void register(String firstName, String lastName, String email,
                         String username, String password, UserRole role,
                         String phone, String city) {
        // Bước 1: Kiểm tra username chưa dùng
        if (userRepository.existsByUsername(username)) {
            throw new RuntimeException("Tên đăng nhập đã tồn tại");
        }

        // Bước 2: Ghép họ và tên (trim để bỏ khoảng trắng thừa)
        String fullName = firstName.trim() + " " + lastName.trim();

        // Bước 3: Đăng ký qua repository — password sẽ được hash trong UserRepository.register()
        User created = userRepository.register(username, password, email, fullName, role);

        // Bước 4: Kiểm tra kết quả
        if (created == null) {
            // Trường hợp này xảy ra khi DB lỗi sau khi đã pass qua existsByUsername()
            throw new RuntimeException("Đăng ký thất bại. Vui lòng thử lại.");
        }
        // Đăng ký thành công — không trả về gì (LoginController sẽ chuyển hướng)
    }
}
