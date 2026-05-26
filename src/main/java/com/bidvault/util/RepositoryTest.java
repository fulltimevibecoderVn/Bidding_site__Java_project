package com.bidvault.util;

import com.bidvault.DATA.UserRepository;

/**
 * Tiện ích kiểm tra hoạt động của {@link UserRepository}.
 *
 * <p>Chạy thủ công để xác nhận các phương thức truy vấn user hoạt động đúng.
 * Không thuộc luồng chạy chính của ứng dụng.</p>
 *
 * <p>Cách chạy:</p>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.RepositoryTest"
 * </pre>
 */
public class RepositoryTest {

    /**
     * Điểm vào chương trình — thực hiện một số truy vấn mẫu và in kết quả.
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        UserRepository repo = new UserRepository();

        var user = repo.findByUsername("testuser");
        System.out.println("findByUsername: " + user);

        boolean exists = repo.existsByUsername("testuser");
        System.out.println("existsByUsername: " + exists);
    }
}
