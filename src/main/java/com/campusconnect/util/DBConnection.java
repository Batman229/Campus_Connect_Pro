package com.campusconnect.util;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens connections to MySQL. All connection settings live in ONE place:
 * environment variables (DB_URL, DB_USER, DB_PASSWORD) win, otherwise db.properties is used.
 */
public final class DBConnection {

    private static final String URL;
    private static final String USER;
    private static final String PASSWORD;

    static {
        Properties props = new Properties();
        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        URL = pick("DB_URL", props.getProperty("db.url"));
        USER = pick("DB_USER", props.getProperty("db.user"));
        PASSWORD = pick("DB_PASSWORD", props.getProperty("db.password"));
    }

    private DBConnection() {
    }

    private static String pick(String envName, String fallback) {
        String value = System.getenv(envName);
        return (value != null && !value.isBlank()) ? value : fallback;
    }

    /** Returns a new connection. Always close it (try-with-resources). */
    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver not found in WEB-INF/lib", e);
        }
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}
