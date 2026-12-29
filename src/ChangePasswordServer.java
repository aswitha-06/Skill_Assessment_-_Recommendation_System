
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class ChangePasswordServer {

    private static final int ITERATIONS = 120000;
    private static final int KEY_LENGTH = 256;

    public static void register(HttpServer server) {

        server.createContext("/change-password", exchange -> {

            exchange.getResponseHeaders().add(
                "Access-Control-Allow-Origin", "*"
            );

            exchange.getResponseHeaders().add(
                "Access-Control-Allow-Methods", "POST, OPTIONS"
            );

            exchange.getResponseHeaders().add(
                "Access-Control-Allow-Headers", "Content-Type"
            );

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
                return;
            }

            try {

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        exchange.getRequestBody(),
                        StandardCharsets.UTF_8
                    )
                );

                StringBuilder body = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }

                String studentId = "";
                String currentPassword = "";
                String newPassword = "";

                String[] fields = body.toString().split("&");

                for (String field : fields) {

                    String[] pair = field.split("=", 2);

                    if (pair.length == 2) {

                        String key = URLDecoder.decode(
                            pair[0], StandardCharsets.UTF_8
                        );

                        String value = URLDecoder.decode(
                            pair[1], StandardCharsets.UTF_8
                        );

                        if (key.equals("studentId")) {
                            studentId = value;
                        }

                        if (key.equals("currentPassword")) {
                            currentPassword = value;
                        }

                        if (key.equals("newPassword")) {
                            newPassword = value;
                        }
                    }
                }

                if (studentId.isBlank()
                    || currentPassword.isEmpty()
                    || newPassword.isEmpty()) {

                    sendResponse(exchange, 400,
                        "{\"message\":\"All fields are required\"}");
                    return;
                }

                if (newPassword.length() < 8) {
                    sendResponse(exchange, 400,
                        "{\"message\":\"New password must contain at least 8 characters\"}");
                    return;
                }

                int id;

                try {
                    id = Integer.parseInt(studentId);
                } catch (NumberFormatException e) {
                    sendResponse(exchange, 400,
                        "{\"message\":\"Invalid student ID\"}");
                    return;
                }

                String sql = """
                    SELECT password
                    FROM students
                    WHERE student_id = ?
                    """;

                try (Connection con = DBConnection.getConnection()) {

                    if (con == null) {
                        sendResponse(exchange, 500,
                            "{\"message\":\"Database connection failed\"}");
                        return;
                    }

                    try (PreparedStatement ps = con.prepareStatement(sql)) {

                        ps.setInt(1, id);

                        try (ResultSet rs = ps.executeQuery()) {

                            if (!rs.next()) {
                                sendResponse(exchange, 404,
                                    "{\"message\":\"Student not found\"}");
                                return;
                            }

                            String storedPassword =
                                rs.getString("password");

                            boolean validPassword;

                            if (storedPassword.contains(":")) {

                                validPassword = verifyPassword(
                                    currentPassword, storedPassword
                                );

                            } else {

                                validPassword =
                                    currentPassword.equals(storedPassword);
                            }

                            if (!validPassword) {
                                sendResponse(exchange, 401,
                                    "{\"message\":\"Current password is incorrect\"}");
                                return;
                            }

                            if (currentPassword.equals(newPassword)) {
                                sendResponse(exchange, 400,
                                    "{\"message\":\"New password must be different from current password\"}");
                                return;
                            }

                            String hashedPassword =
                                hashPassword(newPassword);

                            String updateSql = """
                                UPDATE students
                                SET password = ?
                                WHERE student_id = ?
                                """;

                            try (PreparedStatement update =
                                con.prepareStatement(updateSql)) {

                                update.setString(1, hashedPassword);
                                update.setInt(2, id);

                                int rows = update.executeUpdate();

                                if (rows > 0) {
                                    sendResponse(exchange, 200,
                                        "{\"message\":\"Password changed successfully! Please log in again.\"}");
                                } else {
                                    sendResponse(exchange, 500,
                                        "{\"message\":\"Password update failed\"}");
                                }
                            }
                        }
                    }
                }

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"message\":\"Server error while changing password\"}");
            }
        });
        System.out.println(
            "Change Password Server running at http://localhost:8087"
        );
    }

    private static String hashPassword(String password)
        throws Exception {

        byte[] salt = new byte[16];

        new SecureRandom().nextBytes(salt);

        PBEKeySpec spec = new PBEKeySpec(
            password.toCharArray(),
            salt,
            ITERATIONS,
            KEY_LENGTH
        );

        byte[] hash = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .getEncoded();

        spec.clearPassword();

        return Base64.getEncoder().encodeToString(salt)
            + ":"
            + Base64.getEncoder().encodeToString(hash);
    }

    private static boolean verifyPassword(
        String password, String storedPassword
    ) throws Exception {

        String[] parts = storedPassword.split(":");

        if (parts.length != 2) {
            return false;
        }

        byte[] salt = Base64.getDecoder().decode(parts[0]);
        byte[] originalHash = Base64.getDecoder().decode(parts[1]);

        PBEKeySpec spec = new PBEKeySpec(
            password.toCharArray(),
            salt,
            ITERATIONS,
            KEY_LENGTH
        );

        byte[] newHash = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .getEncoded();

        spec.clearPassword();

        return MessageDigest.isEqual(originalHash, newHash);
    }

    private static void sendResponse(
        HttpExchange exchange,
        int status,
        String response
    ) throws IOException {

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
