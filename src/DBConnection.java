import java.sql.Connection;
import java.sql.DriverManager;

public class DBConnection {

    public static Connection getConnection() {

        Connection con = null;

        try {

            String url = System.getenv("SKILL_DB_URL");
            String username = System.getenv("SKILL_DB_USER");
            String password = System.getenv("SKILL_DB_PASSWORD");

            // Local database defaults
            if (url == null || url.isBlank()) {
                url = "jdbc:mysql://localhost:3306/skill_assessment";
            }

            if (username == null || username.isBlank()) {
                username = "root";
            }

            if (password == null) {
                throw new IllegalStateException(
                    "SKILL_DB_PASSWORD environment variable is not set"
                );
            }

            con = DriverManager.getConnection(
                    url,
                    username,
                    password
            );

            System.out.println("Database connected successfully!");

        } catch (Exception e) {
            System.out.println("Database connection failed!");
            e.printStackTrace();
        }

        return con;
    }
}