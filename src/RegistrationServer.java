
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.security.SecureRandom;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.SecretKeyFactory;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class RegistrationServer {

    public static void register(HttpServer server) {

        server.createContext("/register", exchange -> {

            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Origin", "*"
            );
            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Methods", "POST, OPTIONS"
            );
            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Headers", "Content-Type"
            );

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405, "Method not allowed");
                return;
            }

            try {
                String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
                );

                Map<String, String> data = new HashMap<>();

                for (String pair : body.split("&")) {
                    String[] parts = pair.split("=", 2);

                    if (parts.length == 2) {
                        String key = URLDecoder.decode(
                            parts[0], StandardCharsets.UTF_8
                        );
                        String value = URLDecoder.decode(
                            parts[1], StandardCharsets.UTF_8
                        );
                        data.put(key, value);
                    }
                }

                String name = data.get("name");
                String email = data.get("email");
                String password = data.get("password");

                if (name == null || email == null ||
                    password == null || name.isBlank() ||
                    email.isBlank() || password.isBlank()) {

                    sendResponse(exchange, 400,
                        "Please fill in all fields.");
                    return;
                }

                String hashedPassword = hashPassword(password);

                Connection con = DBConnection.getConnection();

                String query = "INSERT INTO students " +
                    "(student_name, email, password) VALUES (?, ?, ?)";

                PreparedStatement ps = con.prepareStatement(query);

                ps.setString(1, name);
                ps.setString(2, email);
                ps.setString(3, hashedPassword);

                ps.executeUpdate();

                ps.close();
                con.close();

                sendResponse(exchange, 200,
                    "Registration successful!");

            } catch (java.sql.SQLIntegrityConstraintViolationException e) {
                sendResponse(exchange, 409,
                    "This email is already registered.");
            } catch (Exception e) {
                e.printStackTrace();
                sendResponse(exchange, 500,
                    "Registration failed. Please try again.");
            }
        });
    }

    private static String hashPassword(String password)
            throws Exception {

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);

        PBEKeySpec spec = new PBEKeySpec(
            password.toCharArray(), salt, 120000, 256
        );

        byte[] hash = SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .getEncoded();

        spec.clearPassword();

        return Base64.getEncoder().encodeToString(salt)
            + ":" +
            Base64.getEncoder().encodeToString(hash);
    }

    private static void sendResponse(
            HttpExchange exchange, int status, String message)
            throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type", "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}
