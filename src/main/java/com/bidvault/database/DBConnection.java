package com.bidvault.database;

import com.bidvault.DATA.DatabaseManager;

import java.sql.Connection;

/**
 * DBConnection — thin wrapper tương thích ngược với các util class cũ.
 * Delegate về DatabaseManager (Singleton chính của hệ thống).
 */
public class DBConnection {

    private DBConnection() {}

    /** Lấy Connection từ DatabaseManager singleton. */
    public static Connection getConnection() {
        return DatabaseManager.getInstance().getConnection();
    }
}
