package com.bidvault.util;

import com.bidvault.database.DBConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

public class DatabaseInspector {

    public static void main(String[] args) {

        try (

                Connection conn =
                        DBConnection.getConnection();

                Statement stmt =
                        conn.createStatement()

        ) {

            ResultSet rs = stmt.executeQuery(
                    "SELECT * FROM users"
            );

            while (rs.next()) {

                System.out.println(
                        "ID: " + rs.getInt("id")
                );

                System.out.println(
                        "USERNAME: " +
                                rs.getString("username")
                );

                System.out.println(
                        "PASSWORD: " +
                                rs.getString("password")
                );

                System.out.println(
                        "ROLE: " +
                                rs.getString("role")
                );

                System.out.println(
                        "----------------"
                );
            }

        } catch (Exception e) {

            e.printStackTrace();

        }
    }
}