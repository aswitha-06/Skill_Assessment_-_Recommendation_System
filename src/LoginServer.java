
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

public class LoginServer {

    private static final int ITERATIONS = 120000;
    private static final int KEY_LENGTH = 256;

    public static void register(HttpServer server) {

        server.createContext("/login", exchange -> {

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

                String email = "";
                String password = "";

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

                        if (key.equals("email")) {
                            email = value;
                        }

                        if (key.equals("password")) {
                            password = value;
                        }
                    }
                }

                if (email.isBlank() || password.isEmpty()) {
                    sendResponse(exchange, 400,
                        "{\"message\":\"Email and password are required\"}");
                    return;
                }

                String sql = """
                    SELECT student_id, student_name, email, password
                    FROM students
                    WHERE email = ?
                    """;

                try (Connection con = DBConnection.getConnection()) {

                    if (con == null) {
                        sendResponse(exchange, 500,
                            "{\"message\":\"Database connection failed\"}");
                        return;
                    }

                    try (PreparedStatement ps = con.prepareStatement(sql)) {

                        ps.setString(1, email);

                        try (ResultSet rs = ps.executeQuery()) {

                            if (!rs.next()) {
                                sendResponse(exchange, 401,
                                    "{\"message\":\"Invalid email or password\"}");
                                return;
                            }

                            int studentId = rs.getInt("student_id");
                            String studentName = rs.getString("student_name");
                            String studentEmail = rs.getString("email");
                            String storedPassword = rs.getString("password");

                            boolean validPassword;

                            if (storedPassword.contains(":")) {

                                validPassword = verifyPassword(
                                    password, storedPassword
                                );

                            } else {

                                validPassword = password.equals(storedPassword);

                                if (validPassword) {

                                    String hashedPassword =
                                        hashPassword(password);

                                    String updateSql = """
                                        UPDATE students
                                        SET password = ?
                                        WHERE student_id = ?
                                        """;

                                    try (PreparedStatement update =
                                        con.prepareStatement(updateSql)) {

                                        update.setString(1, hashedPassword);
                                        update.setInt(2, studentId);
                                        update.executeUpdate();
                                    }
                                }
                            }

                            if (validPassword) {

                                String response =
                                    "{\"message\":\"Login successful!\","
                                    + "\"student_id\":" + studentId + ","
                                    + "\"student_name\":\""
                                    + escape(studentName) + "\","
                                    + "\"email\":\""
                                    + escape(studentEmail) + "\"}";

                                sendResponse(exchange, 200, response);

                            } else {

                                sendResponse(exchange, 401,
                                    "{\"message\":\"Invalid email or password\"}");
                            }
                        }
                    }
                }

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"message\":\"Login failed due to a server error\"}");
            }
        });
        System.out.println(
            "Login Server running at http://localhost:8081"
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

    private static String escape(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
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
