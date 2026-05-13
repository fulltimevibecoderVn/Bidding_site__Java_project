package com.bidvault.database;

import com.bidvault.DATA.DatabaseManager;

import java.sql.Connection;

/**
 * DBConnection — thin wrapper, uỷ quyền cho DatabaseManager.
 * Giữ lại class này để không phá vỡ các import cũ.
 */
public class DBConnection {

    public static Connection getConnection() {
        return DatabaseManager.getInstance().getConnection();
    }
}
