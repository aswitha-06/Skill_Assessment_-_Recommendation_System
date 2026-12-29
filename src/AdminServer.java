import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class AdminServer {

    private static final String DB_URL =
        System.getenv().getOrDefault(
                "SKILL_DB_URL",
                "jdbc:mysql://localhost:3306/skill_assessment"
        );

    private static final String DB_USER =
            System.getenv().getOrDefault(
                    "SKILL_DB_USER",
                    "root"
            );

    private static final String DB_PASSWORD =
            System.getenv("SKILL_DB_PASSWORD");

    private static final int ITERATIONS = 120000;

    private static final SecureRandom random =
            new SecureRandom();

    private static final Map<String, Integer> sessions =
            new ConcurrentHashMap<>();

    public static void register(HttpServer server) throws Exception {

        createFirstAdmin();

        server.createContext(
            "/admin/login", AdminServer::handleLogin
        );

        server.createContext(
            "/admin/verify", AdminServer::handleVerify
        );

        server.createContext(
            "/admin/logout", AdminServer::handleLogout
        );

        server.createContext(
            "/admin/stats", AdminServer::handleStats
        );

        server.createContext(
            "/admin/questions", AdminServer::handleQuestions
        );

        server.createContext(
            "/admin/students", AdminServer::handleStudents
        );

        server.createContext(
            "/admin/performance",
            AdminServer::handleAdminPerformance
        );
    }

    // DATABASE CONNECTION

    private static Connection getConnection()
            throws SQLException {

        return DriverManager.getConnection(
                DB_URL, DB_USER, DB_PASSWORD);
    }

    // CREATE FIRST ADMIN

    private static void createFirstAdmin() throws Exception {

    try (Connection con = getConnection()) {

        String countQuery =
                "SELECT COUNT(*) FROM admins";

        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(countQuery)) {

            rs.next();

            if (rs.getInt(1) > 0) {
                return;
            }
        }

        try (Scanner scanner = new Scanner(System.in)) {

            System.out.println("Create First Admin");

            System.out.print("Admin Name: ");
            String name = scanner.nextLine().trim();

            System.out.print("Admin Email: ");
            String email = scanner.nextLine()
                    .trim().toLowerCase();

            System.out.print("Admin Password: ");

            Console console = System.console();

            String password;

            if (console != null) {
                password = new String(
                        console.readPassword());
            } else {
                password = scanner.nextLine();
            }

            if (name.isEmpty() ||
                    email.isEmpty() ||
                    password.length() < 8) {

                throw new IllegalArgumentException(
                        "Name and email required. " +
                        "Password must contain at least 8 characters.");
            }

            String hashedPassword =
                    hashPassword(password);

            String insertQuery =
                    "INSERT INTO admins " +
                    "(admin_name, email, password_hash) " +
                    "VALUES (?, ?, ?)";

            try (PreparedStatement ps =
                         con.prepareStatement(insertQuery)) {

                ps.setString(1, name);
                ps.setString(2, email);
                ps.setString(3, hashedPassword);

                ps.executeUpdate();
            }

            System.out.println(
                    "Admin account created successfully!");
        }
    }
}

    // PASSWORD HASHING

    private static String hashPassword(String password)
            throws Exception {

        byte[] salt = new byte[16];
        random.nextBytes(salt);

        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(),
                salt,
                ITERATIONS,
                256
        );

        try {
            byte[] hash = SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();

            return ITERATIONS + ":" +
                    Base64.getEncoder().encodeToString(salt) +
                    ":" +
                    Base64.getEncoder().encodeToString(hash);

        } finally {
            spec.clearPassword();
        }
    }

    // PASSWORD VERIFICATION

    private static boolean verifyPassword(
            String password,
            String storedHash) {

        try {
            String[] parts = storedHash.split(":");

            int iterations =
                    Integer.parseInt(parts[0]);

            byte[] salt =
                    Base64.getDecoder().decode(parts[1]);

            byte[] originalHash =
                    Base64.getDecoder().decode(parts[2]);

            PBEKeySpec spec = new PBEKeySpec(
                    password.toCharArray(),
                    salt,
                    iterations,
                    256
            );

            byte[] testHash;

            try {
                testHash = SecretKeyFactory
                        .getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec)
                        .getEncoded();

            } finally {
                spec.clearPassword();
            }

            return java.security.MessageDigest.isEqual(
                    originalHash, testHash);

        } catch (Exception e) {
            return false;
        }
    }

    // LOGIN

    private static void handleLogin(
            HttpExchange exchange) throws IOException {
        
        if (handlePreflight(exchange)) return;
        
        if (!exchange.getRequestMethod()
                .equalsIgnoreCase("POST")) {

            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        try {
            Map<String, String> data =
                    parseForm(readBody(exchange));

            String email = data.getOrDefault("email", "")
                    .trim().toLowerCase();

            String password =
                    data.getOrDefault("password", "");

            String query =
                    "SELECT admin_id, admin_name, password_hash " +
                    "FROM admins WHERE email = ?";

            try (Connection con = getConnection();
                 PreparedStatement ps =
                         con.prepareStatement(query)) {

                ps.setString(1, email);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next() &&
                            verifyPassword(
                                    password,
                                    rs.getString("password_hash"))) {

                        int adminId =
                                rs.getInt("admin_id");

                        String adminName =
                                rs.getString("admin_name");

                        byte[] tokenBytes = new byte[32];
                        random.nextBytes(tokenBytes);

                        String token = Base64
                                .getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(tokenBytes);

                        sessions.put(token, adminId);

                        String json =
                                "{\"message\":\"Login successful\"," +
                                "\"adminName\":\"" +
                                escapeJson(adminName) + "\"," +
                                "\"token\":\"" + token + "\"}";

                        sendResponse(exchange, 200, json);

                    } else {
                        sendResponse(exchange, 401,
                                "{\"message\":\"Invalid email or password\"}");
                    }
                }
            }

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Server error\"}");
        }
    }

    // SESSION VERIFICATION

    private static void handleVerify(
            HttpExchange exchange) throws IOException {

        if (handlePreflight(exchange)) return;

        if (!exchange.getRequestMethod()
                .equalsIgnoreCase("GET")) {

            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        Integer adminId = getAuthenticatedAdmin(exchange);

        if (adminId == null) {
            sendResponse(exchange, 401,
                    "{\"valid\":false}");
            return;
        }

        sendResponse(exchange, 200,
                "{\"valid\":true}");
    }

    // LOGOUT

    private static void handleLogout(
            HttpExchange exchange) throws IOException {

        if (handlePreflight(exchange)) return;

        if (!exchange.getRequestMethod()
                .equalsIgnoreCase("POST")) {

            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        String token = getToken(exchange);

        if (token != null) {
            sessions.remove(token);
        }

        sendResponse(exchange, 200,
                "{\"message\":\"Logged out successfully\"}");
    }

    // AUTHENTICATION HELPERS

    private static String getToken(
            HttpExchange exchange) {

        String header = exchange.getRequestHeaders()
                .getFirst("Authorization");

        if (header != null &&
                header.startsWith("Bearer ")) {

            return header.substring(7);
        }

        return null;
    }

    private static Integer getAuthenticatedAdmin(
            HttpExchange exchange) {

        String token = getToken(exchange);

        return token == null ? null : sessions.get(token);
    }

    // READ REQUEST BODY

    private static String readBody(
            HttpExchange exchange) throws IOException {

        return new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );
    }

    // FORM DATA PARSER

    private static Map<String, String> parseForm(
            String body) {

        Map<String, String> map = new HashMap<>();

        for (String pair : body.split("&")) {

            String[] parts = pair.split("=", 2);

            if (parts.length == 2) {

                map.put(
                        java.net.URLDecoder.decode(
                                parts[0], StandardCharsets.UTF_8),

                        java.net.URLDecoder.decode(
                                parts[1], StandardCharsets.UTF_8)
                );
            }
        }

        return map;
    }

    // JSON ESCAPING

    private static String escapeJson(String value) {

        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    // CORS

    private static boolean handlePreflight(
            HttpExchange exchange) throws IOException {

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Origin", "*");

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Methods",
                "GET, POST, PUT, DELETE, OPTIONS");

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Headers",
                "Content-Type, Authorization");

        if (exchange.getRequestMethod()
                .equalsIgnoreCase("OPTIONS")) {

            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return true;
        }

        return false;
    }

    // SEND JSON RESPONSE

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String response) throws IOException {

        byte[] bytes =
                response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "application/json; charset=UTF-8");

        exchange.sendResponseHeaders(
                status, bytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
    private static void handleStats(
        HttpExchange exchange) throws IOException {

        if (handlePreflight(exchange)) return;
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        if (getAuthenticatedAdmin(exchange) == null) {
            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");
            return;
        }

        String query =
                "SELECT " +
                "(SELECT COUNT(*) FROM students) AS total_students, " +
                "(SELECT COUNT(*) FROM assessments) AS total_assessments, " +
                "(SELECT COUNT(*) FROM questions) AS total_questions, " +
                "(SELECT COALESCE(AVG(percentage), 0) FROM skill_results) AS average_score";

        try (Connection con = getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {

                String json = String.format(
                        java.util.Locale.US,
                        "{\"totalStudents\":%d," +
                        "\"totalAssessments\":%d," +
                        "\"totalQuestions\":%d," +
                        "\"averageScore\":%.2f}",
                        rs.getInt("total_students"),
                        rs.getInt("total_assessments"),
                        rs.getInt("total_questions"),
                        rs.getDouble("average_score")
                );

                sendResponse(exchange, 200, json);
            }

        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to load statistics\"}");
        }
    }

    // LIST QUESTIONS FOR ADMIN
    private static void handleQuestions(HttpExchange exchange)
            throws IOException {

        if (handlePreflight(exchange)) return;
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        // GET ONE QUESTION
        if (path.matches("/admin/questions/[0-9]+/?")
                && method.equalsIgnoreCase("GET")) {

            handleGetQuestion(exchange);
            return;
        }

        // UPDATE QUESTION
        if (method.equalsIgnoreCase("PUT")) {

            handleUpdateQuestion(exchange);
            return;
        }

        // DELETE QUESTION
        if (method.equalsIgnoreCase("DELETE")) {

            handleDeleteQuestion(exchange);
            return;
        }
        if (exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            handleAddQuestion(exchange);
            return;
        }
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        if (getAuthenticatedAdmin(exchange) == null) {
            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");
            return;
        }

        String skill = "";
        try {
            String queryString = exchange.getRequestURI().getRawQuery();
            if (queryString != null) {
                skill = parseForm(queryString).getOrDefault("skill", "").trim();
            }
        } catch (IllegalArgumentException e) {
            sendResponse(exchange, 400, "{\"message\":\"Invalid filter\"}");
            return;
        }

        if (skill.equalsIgnoreCase("all")) skill = "";

        if (!skill.isEmpty() &&
                !Arrays.asList("Java", "SQL", "Python").contains(skill)) {
            sendResponse(exchange, 400, "{\"message\":\"Invalid skill\"}");
            return;
        }

        String sql = "SELECT q.question_id, s.skill_name, q.question_text, " +
                "q.topic, q.difficulty FROM questions q " +
                "JOIN skills s ON q.skill_id = s.skill_id " +
                (skill.isEmpty() ? "" : "WHERE s.skill_name = ? ") +
                "ORDER BY q.question_id";

        try (Connection con = getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            if (!skill.isEmpty()) ps.setString(1, skill);

            try (ResultSet rs = ps.executeQuery()) {
                StringBuilder json = new StringBuilder("{\"questions\":[");
                boolean first = true;

                while (rs.next()) {
                    if (!first) json.append(",");
                    first = false;
                    json.append("{")
                        .append("\"questionId\":").append(rs.getInt("question_id")).append(",")
                        .append("\"skill\":").append(jsonString(rs.getString("skill_name"))).append(",")
                        .append("\"question\":").append(jsonString(rs.getString("question_text"))).append(",")
                        .append("\"topic\":").append(jsonString(rs.getString("topic"))).append(",")
                        .append("\"difficulty\":").append(jsonString(rs.getString("difficulty")))
                        .append("}");
                }

                json.append("]}");
                sendResponse(exchange, 200, json.toString());
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to load questions\"}");
        }
    }

    private static String jsonString(String value) {
        if (value == null) return "null";
        StringBuilder result = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': result.append("\\\""); break;
                case '\\': result.append("\\\\"); break;
                case '\b': result.append("\\b"); break;
                case '\f': result.append("\\f"); break;
                case '\n': result.append("\\n"); break;
                case '\r': result.append("\\r"); break;
                case '\t': result.append("\\t"); break;
                default:
                    if (c < 32) result.append(String.format("\\u%04x", (int)c));
                    else result.append(c);
            }
        }
        return result.append("\"").toString();
    }


    // ADD QUESTION (POST /admin/questions)
    private static void handleAddQuestion(HttpExchange exchange)
            throws IOException {

        if (getAuthenticatedAdmin(exchange) == null) {
            sendResponse(exchange, 401, "{\"message\":\"Unauthorized\"}");
            return;
        }

        Map<String, String> data;
        try {
            data = parseForm(readBody(exchange));
        } catch (IllegalArgumentException e) {
            sendResponse(exchange, 400, "{\"message\":\"Invalid form data\"}");
            return;
        }

        String skill = data.getOrDefault("skill", "").trim();
        String question = data.getOrDefault("question", "").trim();
        String a = data.getOrDefault("optionA", "").trim();
        String b = data.getOrDefault("optionB", "").trim();
        String c = data.getOrDefault("optionC", "").trim();
        String d = data.getOrDefault("optionD", "").trim();
        String correct = data.getOrDefault("correctOption", "").trim();
        String topic = data.getOrDefault("topic", "").trim();
        String difficulty = data.getOrDefault("difficulty", "").trim();

        if (!Arrays.asList("Java", "SQL", "Python").contains(skill)
                || question.isEmpty() || a.isEmpty() || b.isEmpty()
                || c.isEmpty() || d.isEmpty() || topic.isEmpty()
                || !Arrays.asList("A", "B", "C", "D").contains(correct)
                || !Arrays.asList("Easy", "Medium", "Hard").contains(difficulty)) {
            sendResponse(exchange, 400,
                    "{\"message\":\"Fill all fields and select valid values\"}");
            return;
        }

        String sql = "INSERT INTO questions " +
                "(skill_id, question_text, option_a, option_b, option_c, " +
                "option_d, correct_option, difficulty, topic) " +
                "SELECT skill_id, ?, ?, ?, ?, ?, ?, ?, ? " +
                "FROM skills WHERE skill_name = ?";

        try (Connection con = getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, question);
            ps.setString(2, a);
            ps.setString(3, b);
            ps.setString(4, c);
            ps.setString(5, d);
            ps.setString(6, correct);
            ps.setString(7, difficulty);
            ps.setString(8, topic);
            ps.setString(9, skill);

            if (ps.executeUpdate() != 1) {
                sendResponse(exchange, 400, "{\"message\":\"Skill not found\"}");
                return;
            }

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    sendResponse(exchange, 201,
                            "{\"message\":\"Question added successfully\",\"questionId\":"
                                    + keys.getInt(1) + "}");
                } else {
                    sendResponse(exchange, 201,
                            "{\"message\":\"Question added successfully\"}");
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "{\"message\":\"Failed to add question\"}");
        }
    }
    // GET QUESTION ID FROM URL

    private static int getQuestionId(HttpExchange exchange) {

        String path = exchange.getRequestURI().getPath();

        String[] parts = path.split("/");

        int id = Integer.parseInt(parts[parts.length - 1]);

        if (id <= 0) {
            throw new IllegalArgumentException("Invalid question ID");
        }

        return id;
    }


    // GET SINGLE QUESTION FOR EDITING

    private static void handleGetQuestion(
            HttpExchange exchange) throws IOException {

        if (getAuthenticatedAdmin(exchange) == null) {
            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");
            return;
        }

        try {

            int id = getQuestionId(exchange);

            String sql =
                    "SELECT q.*, s.skill_name " +
                    "FROM questions q " +
                    "JOIN skills s ON q.skill_id = s.skill_id " +
                    "WHERE q.question_id = ?";

            try (Connection con = getConnection();
                PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, id);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next()) {
                        sendResponse(exchange, 404,
                                "{\"message\":\"Question not found\"}");
                        return;
                    }

                    String json = "{"
                            + "\"questionId\":" + id + ","
                            + "\"skill\":" + jsonString(rs.getString("skill_name")) + ","
                            + "\"question\":" + jsonString(rs.getString("question_text")) + ","
                            + "\"optionA\":" + jsonString(rs.getString("option_a")) + ","
                            + "\"optionB\":" + jsonString(rs.getString("option_b")) + ","
                            + "\"optionC\":" + jsonString(rs.getString("option_c")) + ","
                            + "\"optionD\":" + jsonString(rs.getString("option_d")) + ","
                            + "\"correctOption\":" + jsonString(rs.getString("correct_option")) + ","
                            + "\"topic\":" + jsonString(rs.getString("topic")) + ","
                            + "\"difficulty\":" + jsonString(rs.getString("difficulty"))
                            + "}";

                    sendResponse(exchange, 200, json);
                }
            }

        } catch (IllegalArgumentException e) {

            sendResponse(exchange, 400,
                    "{\"message\":\"Invalid question ID\"}");

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to load question\"}");
        }
    }


    // UPDATE QUESTION

    private static void handleUpdateQuestion(
            HttpExchange exchange) throws IOException {

        if (getAuthenticatedAdmin(exchange) == null) {
            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");
            return;
        }

        try {

            int id = getQuestionId(exchange);

            Map<String, String> data =
                    parseForm(readBody(exchange));

            String skill = data.getOrDefault("skill", "").trim();
            String question = data.getOrDefault("question", "").trim();

            String a = data.getOrDefault("optionA", "").trim();
            String b = data.getOrDefault("optionB", "").trim();
            String c = data.getOrDefault("optionC", "").trim();
            String d = data.getOrDefault("optionD", "").trim();

            String correct =
                    data.getOrDefault("correctOption", "").trim();

            String topic =
                    data.getOrDefault("topic", "").trim();

            String difficulty =
                    data.getOrDefault("difficulty", "").trim();

            if (!Arrays.asList("Java", "SQL", "Python").contains(skill)
                    || question.isEmpty()
                    || a.isEmpty() || b.isEmpty()
                    || c.isEmpty() || d.isEmpty()
                    || topic.isEmpty()
                    || !Arrays.asList("A", "B", "C", "D").contains(correct)
                    || !Arrays.asList("Easy", "Medium", "Hard").contains(difficulty)) {

                sendResponse(exchange, 400,
                        "{\"message\":\"Fill all fields correctly\"}");
                return;
            }

            String sql =
                    "UPDATE questions SET " +
                    "skill_id = (SELECT skill_id FROM skills WHERE skill_name = ?), " +
                    "question_text = ?, " +
                    "option_a = ?, option_b = ?, " +
                    "option_c = ?, option_d = ?, " +
                    "correct_option = ?, " +
                    "topic = ?, difficulty = ? " +
                    "WHERE question_id = ?";

            try (Connection con = getConnection()) {

                // Prevent changes to previously attempted questions.

                try (PreparedStatement check = con.prepareStatement(
                        "SELECT COUNT(*) FROM assessment_answers WHERE question_id = ?")) {

                    check.setInt(1, id);

                    try (ResultSet rs = check.executeQuery()) {

                        rs.next();

                        if (rs.getInt(1) > 0) {

                            sendResponse(exchange, 409,
                                    "{\"message\":\"Cannot edit: students have already attempted this question.\"}");

                            return;
                        }
                    }
                }

                try (PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setString(1, skill);
                    ps.setString(2, question);
                    ps.setString(3, a);
                    ps.setString(4, b);
                    ps.setString(5, c);
                    ps.setString(6, d);
                    ps.setString(7, correct);
                    ps.setString(8, topic);
                    ps.setString(9, difficulty);
                    ps.setInt(10, id);

                    ps.executeUpdate();

                    // MySQL may return zero when nothing changed.
                    try (PreparedStatement check = con.prepareStatement(
                            "SELECT 1 FROM questions WHERE question_id = ?")) {

                        check.setInt(1, id);

                        try (ResultSet rs = check.executeQuery()) {

                            if (!rs.next()) {

                                sendResponse(exchange, 404,
                                        "{\"message\":\"Question not found\"}");

                                return;
                            }
                        }
                    }

                    sendResponse(exchange, 200,
                            "{\"message\":\"Question updated successfully\"}");
                }
            }

        } catch (IllegalArgumentException e) {

            sendResponse(exchange, 400,
                    "{\"message\":\"Invalid input\"}");

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to update question\"}");
        }
    }


    // DELETE QUESTION

    private static void handleDeleteQuestion(
            HttpExchange exchange) throws IOException {

        if (getAuthenticatedAdmin(exchange) == null) {

            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");

            return;
        }

        try {

            int id = getQuestionId(exchange);

            try (Connection con = getConnection()) {

                // Protect assessment history.

                String checkSql =
                        "SELECT COUNT(*) FROM assessment_answers " +
                        "WHERE question_id = ?";

                try (PreparedStatement check =
                            con.prepareStatement(checkSql)) {

                    check.setInt(1, id);

                    try (ResultSet rs = check.executeQuery()) {

                        rs.next();

                        if (rs.getInt(1) > 0) {

                            sendResponse(exchange, 409,
                                    "{\"message\":\"Cannot delete: students have already attempted this question.\"}");

                            return;
                        }
                    }
                }

                String deleteSql =
                        "DELETE FROM questions WHERE question_id = ?";

                try (PreparedStatement ps =
                            con.prepareStatement(deleteSql)) {

                    ps.setInt(1, id);

                    if (ps.executeUpdate() == 0) {

                        sendResponse(exchange, 404,
                                "{\"message\":\"Question not found\"}");

                        return;
                    }
                }

                sendResponse(exchange, 200,
                        "{\"message\":\"Question deleted successfully\"}");
            }

        } catch (IllegalArgumentException e) {

            sendResponse(exchange, 400,
                    "{\"message\":\"Invalid question ID\"}");

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Unable to delete question. It may be linked to other records.\"}");
        }
    }
    // ==========================================
    // MANAGE STUDENTS
    // ==========================================

    private static void handleStudents(
            HttpExchange exchange) throws IOException {

        if (handlePreflight(exchange)) return;

        // Verify admin authentication

        if (getAuthenticatedAdmin(exchange) == null) {

            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");

            return;
        }

        String path =
                exchange.getRequestURI().getPath();

        String method =
                exchange.getRequestMethod();

        // DELETE STUDENT

        if (method.equalsIgnoreCase("DELETE")) {

            handleDeleteStudent(exchange);

            return;
        }

        // ONLY GET IS ALLOWED FOR LIST

        if (!method.equalsIgnoreCase("GET")) {

            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");

            return;
        }

        if (!path.equals("/admin/students")) {

            sendResponse(exchange, 404,
                    "{\"message\":\"Endpoint not found\"}");

            return;
        }

        // FETCH ALL REGISTERED STUDENTS

        String sql =
                "SELECT s.student_id, " +
                "s.student_name, " +
                "s.email, " +
                "COUNT(a.assessment_id) AS total_assessments " +
                "FROM students s " +
                "LEFT JOIN assessments a " +
                "ON s.student_id = a.student_id " +
                "GROUP BY s.student_id, " +
                "s.student_name, s.email " +
                "ORDER BY s.student_id";

        try (Connection con = getConnection();
            PreparedStatement ps =
                    con.prepareStatement(sql);
            ResultSet rs = ps.executeQuery()) {

            StringBuilder json =
                    new StringBuilder();

            json.append("{\"students\":[");

            boolean first = true;

            int totalStudents = 0;

            while (rs.next()) {

                if (!first) {

                    json.append(",");
                }

                first = false;

                totalStudents++;

                json.append("{")

                    .append("\"studentId\":")
                    .append(rs.getInt("student_id"))

                    .append(",\"name\":")
                    .append(jsonString(
                            rs.getString("student_name")))

                    .append(",\"email\":")
                    .append(jsonString(
                            rs.getString("email")))

                    .append(",\"totalAssessments\":")
                    .append(rs.getInt(
                            "total_assessments"))

                    .append("}");
            }

            json.append("],");

            json.append("\"totalStudents\":")
                .append(totalStudents);

            json.append("}");

            sendResponse(
                    exchange,
                    200,
                    json.toString()
            );

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to load students\"}");
        }
    }


    // ==========================================
    // DELETE STUDENT
    // ==========================================

    private static void handleDeleteStudent(
            HttpExchange exchange) throws IOException {

        String path =
                exchange.getRequestURI().getPath();

        if (!path.matches(
                "/admin/students/[0-9]+")) {

            sendResponse(exchange, 400,
                    "{\"message\":\"Invalid student ID\"}");

            return;
        }

        try {

            String[] parts = path.split("/");

            int studentId =
                    Integer.parseInt(
                            parts[parts.length - 1]);

            if (studentId <= 0) {

                throw new IllegalArgumentException();
            }

            try (Connection con = getConnection()) {

                // CHECK WHETHER STUDENT EXISTS

                String checkSql =
                        "SELECT student_id " +
                        "FROM students " +
                        "WHERE student_id = ?";

                try (PreparedStatement check =
                            con.prepareStatement(checkSql)) {

                    check.setInt(1, studentId);

                    try (ResultSet rs =
                                check.executeQuery()) {

                        if (!rs.next()) {

                            sendResponse(exchange, 404,
                                    "{\"message\":\"Student not found\"}");

                            return;
                        }
                    }
                }

                // DELETE ONLY IF THERE IS NO
                // ASSESSMENT HISTORY

                String deleteSql =
                        "DELETE FROM students " +
                        "WHERE student_id = ? " +
                        "AND NOT EXISTS (" +
                        "SELECT 1 FROM assessments " +
                        "WHERE student_id = ?" +
                        ")";

                try (PreparedStatement ps =
                            con.prepareStatement(deleteSql)) {

                    ps.setInt(1, studentId);

                    ps.setInt(2, studentId);

                    int deleted =
                            ps.executeUpdate();

                    if (deleted == 0) {

                        sendResponse(exchange, 409,
                                "{\"message\":\"Cannot delete: This student has assessment history.\"}");

                        return;
                    }
                }

                sendResponse(exchange, 200,
                        "{\"message\":\"Student deleted successfully\"}");
            }

        } catch (IllegalArgumentException e) {

            sendResponse(exchange, 400,
                    "{\"message\":\"Invalid student ID\"}");

        } catch (SQLException e) {

            e.printStackTrace();

            if (e.getErrorCode() == 1451) {

                sendResponse(exchange, 409,
                        "{\"message\":\"Cannot delete: This student is linked to existing records.\"}");

            } else {

                sendResponse(exchange, 500,
                        "{\"message\":\"Failed to delete student\"}");
            }
        }
    }
    // =====================================
    // ADMIN ASSESSMENT PERFORMANCE
    // =====================================

    private static void handleAdminPerformance(
            HttpExchange exchange) throws IOException {

        if (handlePreflight(exchange)) return;

        if (!exchange.getRequestMethod()
                .equalsIgnoreCase("GET")) {

            sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        if (getAuthenticatedAdmin(exchange) == null) {

            sendResponse(exchange, 401,
                    "{\"message\":\"Unauthorized\"}");
            return;
        }

        String sql =
                "SELECT a.assessment_id, " +
                "s.student_id, s.student_name, " +
                "sk.skill_name, r.score, " +
                "r.total_questions, r.percentage, " +
                "a.assessment_date " +
                "FROM assessments a " +
                "JOIN students s " +
                "ON a.student_id = s.student_id " +
                "JOIN skill_results r " +
                "ON a.assessment_id = r.assessment_id " +
                "JOIN skills sk " +
                "ON r.skill_id = sk.skill_id " +
                "ORDER BY a.assessment_date DESC, " +
                "a.assessment_id DESC";

        try (Connection con = getConnection();
            PreparedStatement ps = con.prepareStatement(sql);
            ResultSet rs = ps.executeQuery()) {

            StringBuilder json =
                    new StringBuilder("{\"performance\":[");

            boolean first = true;
            int count = 0;

            while (rs.next()) {

                if (!first) {
                    json.append(",");
                }

                json.append("{")
                    .append("\"assessmentId\":")
                    .append(rs.getInt("assessment_id"))
                    .append(",\"studentId\":")
                    .append(rs.getInt("student_id"))
                    .append(",\"studentName\":")
                    .append(jsonString(
                            rs.getString("student_name")))
                    .append(",\"skill\":")
                    .append(jsonString(
                            rs.getString("skill_name")))
                    .append(",\"score\":")
                    .append(rs.getInt("score"))
                    .append(",\"totalQuestions\":")
                    .append(rs.getInt("total_questions"))
                    .append(",\"percentage\":")
                    .append(rs.getDouble("percentage"))
                    .append(",\"date\":")
                    .append(jsonString(
                            rs.getString("assessment_date")))
                    .append("}");

                first = false;
                count++;
            }

            json.append("],\"totalResults\":")
                .append(count)
                .append("}");

            sendResponse(exchange, 200, json.toString());

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(exchange, 500,
                    "{\"message\":\"Failed to load performance\"}");
        }
    }
}