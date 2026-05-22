package com.bidvault.security;

import com.bidvault.DATA.DatabaseManager;

/**
 * PasswordUtil — thin wrapper tương thích ngược với các util class cũ.
 * Delegate về DatabaseManager.hashPassword() (SHA-256).
 */
public class PasswordUtil {

    private PasswordUtil() {}

    /**
     * Hash mật khẩu bằng SHA-256.
     * @param plain mật khẩu dạng plaintext
     * @return chuỗi hex SHA-256
     */
    public static String hashPassword(String plain) {
        return DatabaseManager.hashPassword(plain);
    }
}
