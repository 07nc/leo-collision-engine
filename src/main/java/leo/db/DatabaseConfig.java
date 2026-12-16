package leo.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConfig {
    private DatabaseConfig() {
    }

    public static Connection getConnection() throws SQLException {
        String url = getRequiredSetting("DB_URL");
        String user = getRequiredSetting("DB_USER");
        String password = System.getenv("DB_PASSWORD");
        if (password == null) {
            password = "";
        }
        return DriverManager.getConnection(url, user, password);
    }

    private static String getRequiredSetting(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing environment variable: " + name);
        }
        return value;
    }
}
