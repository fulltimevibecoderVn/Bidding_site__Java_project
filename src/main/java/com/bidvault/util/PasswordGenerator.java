package com.bidvault.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Tiện ích tạo hash BCrypt cho mật khẩu thủ công.
 *
 * <p>Dùng để tạo hash cho mật khẩu cần insert trực tiếp vào DB.
 * Không thuộc luồng chạy chính của ứng dụng.</p>
 *
 * <p>Cách chạy:</p>
 * <pre>
 *   mvn exec:java -Dexec.mainClass="com.bidvault.util.PasswordGenerator"
 * </pre>
 */
public class PasswordGenerator {

    /**
     * Điểm vào chương trình — hash mật khẩu "123" bằng BCrypt và in ra console.
     *
     * @param args Không sử dụng
     */
    public static void main(String[] args) {
        String hash = BCrypt.hashpw("123", BCrypt.gensalt());
        System.out.println(hash);
    }
}
