package com.bidvault.util;

import com.bidvault.repository.DatabaseManager;

public class PasswordUtil {

    private PasswordUtil() {}

    public static String hashPassword(String plain) {
        return DatabaseManager.hashPassword(plain);
    }
}
