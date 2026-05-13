package com.bidvault.util;

import com.bidvault.database.DBConnection;
import com.bidvault.security.PasswordUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;

public class InsertTestUser {

    public static void main(String[] args) {

        String sql =
                "INSERT INTO users " +
                        "(id, username, password, role) " +
                        "VALUES (?, ?, ?, ?)";

        try (

                Connection conn =
                        DBConnection.getConnection();

                PreparedStatement ps =
                        conn.prepareStatement(sql)

        ) {

            ps.setInt(1, 999);

            ps.setString(2, "testuser");

            ps.setString(
                    3,
                    PasswordUtil.hashPassword("123")
            );

            ps.setString(4, "USER");

            ps.executeUpdate();

            System.out.println(
                    "Test user inserted!"
            );

        } catch (Exception e) {

            e.printStackTrace();

        }
    }
}