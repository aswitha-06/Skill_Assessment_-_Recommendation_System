import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public class AssessmentServer {

    private static final int QUESTION_LIMIT = 25;

    public static void register(HttpServer server) {

        // =========================
        // LOAD RANDOM QUESTIONS
        // =========================

        server.createContext("/questions", exchange -> {

            addCorsHeaders(exchange);

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }

            if (!exchange.getRequestMethod().equals("GET")) {
                sendResponse(exchange, 405,
                    "{\"error\":\"Method not allowed\"}");
                return;
            }

            try {
                Map<String, String> params =
                    parseForm(exchange.getRequestURI().getRawQuery());

                String skill = params.get("skill");

                if (skill == null || skill.isBlank()) {
                    sendResponse(exchange, 400,
                        "{\"error\":\"Skill is required\"}");
                    return;
                }

                String sql = """
                    SELECT q.question_id, q.question_text,
                           q.option_a, q.option_b,
                           q.option_c, q.option_d
                    FROM questions q
                    JOIN skills s ON q.skill_id = s.skill_id
                    WHERE s.skill_name = ?
                    ORDER BY RAND()
                    LIMIT ?
                    """;

                StringBuilder json =
                    new StringBuilder("{\"questions\":[");

                int count = 0;

                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps =
                         con.prepareStatement(sql)) {

                    ps.setString(1, skill);
                    ps.setInt(2, QUESTION_LIMIT);

                    try (ResultSet rs = ps.executeQuery()) {

                        while (rs.next()) {

                            if (count > 0) {
                                json.append(",");
                            }

                            count++;

                            json.append("{")
                                .append("\"question_id\":")
                                .append(rs.getInt("question_id"))
                                .append(",\"question_text\":\"")
                                .append(escape(rs.getString("question_text")))
                                .append("\",\"option_a\":\"")
                                .append(escape(rs.getString("option_a")))
                                .append("\",\"option_b\":\"")
                                .append(escape(rs.getString("option_b")))
                                .append("\",\"option_c\":\"")
                                .append(escape(rs.getString("option_c")))
                                .append("\",\"option_d\":\"")
                                .append(escape(rs.getString("option_d")))
                                .append("\"}");
                        }
                    }
                }

                if (count < QUESTION_LIMIT) {
                    sendResponse(exchange, 400,
                        "{\"error\":\"Not enough questions available\"}");
                    return;
                }

                json.append("]}");

                sendResponse(exchange, 200, json.toString());

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"error\":\"Unable to load questions\"}");
            }
        });


        // =========================
        // SUBMIT ASSESSMENT
        // =========================

        server.createContext("/submit", exchange -> {

            addCorsHeaders(exchange);

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
                return;
            }

            try {
                String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
                );

                Map<String, String> params = parseForm(body);

                String studentValue = params.get("studentId");
                String skill = params.get("skill");
                String answersValue = params.get("answers");
                String questionIdsValue = params.get("questionIds");

                boolean autoSubmit = Boolean.parseBoolean(
                    params.get("autoSubmit")
                );

                if (studentValue == null ||
                    skill == null ||
                    answersValue == null ||
                    questionIdsValue == null) {

                    throw new IllegalArgumentException(
                        "Required details are missing"
                    );
                }

                int studentId = Integer.parseInt(studentValue);

                if (studentId <= 0 || skill.isBlank()) {
                    throw new IllegalArgumentException(
                        "Invalid submission details"
                    );
                }

                // =========================
                // READ DISPLAYED QUESTION IDS
                // =========================

                Set<Integer> displayedIds =
                    new LinkedHashSet<>();

                for (String id : questionIdsValue.split(",")) {

                    int questionId = Integer.parseInt(id);

                    if (questionId <= 0 ||
                        !displayedIds.add(questionId)) {

                        throw new IllegalArgumentException(
                            "Invalid or duplicate question ID"
                        );
                    }
                }

                if (displayedIds.size() != QUESTION_LIMIT) {
                    throw new IllegalArgumentException(
                        "Assessment must contain exactly 25 questions"
                    );
                }

                // =========================
                // READ SUBMITTED ANSWERS
                // =========================

                Map<Integer, String> answers =
                    new LinkedHashMap<>();

                if (!answersValue.isBlank()) {

                    for (String item : answersValue.split(",")) {

                        String[] parts = item.split(":", 2);

                        if (parts.length != 2) {
                            throw new IllegalArgumentException(
                                "Invalid answer format"
                            );
                        }

                        int questionId =
                            Integer.parseInt(parts[0]);

                        String option =
                            parts[1].toUpperCase(Locale.ROOT);

                        if (!displayedIds.contains(questionId) ||
                            !option.matches("[ABCD]") ||
                            answers.put(questionId, option) != null) {

                            throw new IllegalArgumentException(
                                "Invalid or duplicate answer"
                            );
                        }
                    }
                }

                if (!autoSubmit &&
                    answers.size() != QUESTION_LIMIT) {

                    throw new IllegalArgumentException(
                        "Please answer all questions"
                    );
                }

                // =========================
                // DATABASE TRANSACTION
                // =========================

                try (Connection con = DBConnection.getConnection()) {

                    con.setAutoCommit(false);

                    try {
                        int skillId;

                        String skillSql = """
                            SELECT skill_id
                            FROM skills
                            WHERE skill_name = ?
                            """;

                        try (PreparedStatement ps =
                                con.prepareStatement(skillSql)) {

                            ps.setString(1, skill);

                            try (ResultSet rs = ps.executeQuery()) {

                                if (!rs.next()) {
                                    throw new IllegalArgumentException(
                                        "Invalid skill"
                                    );
                                }

                                skillId = rs.getInt("skill_id");
                            }
                        }

                        // =========================
                        // VALIDATE ONLY THE 25
                        // DISPLAYED QUESTIONS
                        // =========================

                        String questionSql = """
                            SELECT question_id, correct_option
                            FROM questions
                            WHERE question_id = ?
                            AND skill_id = ?
                            """;

                        Map<Integer, String> correctAnswers =
                            new LinkedHashMap<>();

                        try (PreparedStatement ps =
                                con.prepareStatement(questionSql)) {

                            for (Integer questionId : displayedIds) {

                                ps.setInt(1, questionId);
                                ps.setInt(2, skillId);

                                try (ResultSet rs = ps.executeQuery()) {

                                    if (!rs.next()) {
                                        throw new IllegalArgumentException(
                                            "Invalid question for selected skill"
                                        );
                                    }

                                    correctAnswers.put(
                                        questionId,
                                        rs.getString("correct_option")
                                    );
                                }
                            }
                        }

                        // =========================
                        // CALCULATE SCORE
                        // =========================

                        int totalQuestions = QUESTION_LIMIT;
                        int score = 0;

                        Map<Integer, Boolean> results =
                            new LinkedHashMap<>();

                        for (Integer questionId : displayedIds) {

                            String selectedOption =
                                answers.get(questionId);

                            String correctOption =
                                correctAnswers.get(questionId);

                            boolean correct =
                                selectedOption != null &&
                                correctOption != null &&
                                selectedOption.equalsIgnoreCase(
                                    correctOption
                                );

                            results.put(questionId, correct);

                            if (correct) {
                                score++;
                            }
                        }

                        double percentage =
                            (score * 100.0) / totalQuestions;

                        // =========================
                        // SAVE ASSESSMENT
                        // =========================

                        String insertAssessment = """
                            INSERT INTO assessments
                            (student_id, total_questions, total_score)
                            VALUES (?, ?, ?)
                            """;

                        int assessmentId;

                        try (PreparedStatement ps =
                                con.prepareStatement(
                                    insertAssessment,
                                    Statement.RETURN_GENERATED_KEYS
                                )) {

                            ps.setInt(1, studentId);
                            ps.setInt(2, totalQuestions);
                            ps.setInt(3, score);

                            ps.executeUpdate();

                            try (ResultSet rs = ps.getGeneratedKeys()) {

                                if (!rs.next()) {
                                    throw new SQLException(
                                        "Assessment ID was not generated"
                                    );
                                }

                                assessmentId = rs.getInt(1);
                            }
                        }

                        // =========================
                        // SAVE ALL 25 QUESTIONS
                        // =========================

                        String insertAnswer = """
                            INSERT INTO assessment_answers
                            (assessment_id, question_id,
                             selected_option, is_correct)
                            VALUES (?, ?, ?, ?)
                            """;

                        try (PreparedStatement ps =
                                con.prepareStatement(insertAnswer)) {

                            for (Integer questionId : displayedIds) {

                                String selectedOption =
                                    answers.get(questionId);

                                ps.setInt(1, assessmentId);
                                ps.setInt(2, questionId);

                                if (selectedOption == null) {
                                    ps.setNull(3, Types.VARCHAR);
                                } else {
                                    ps.setString(3, selectedOption);
                                }

                                ps.setBoolean(
                                    4, results.get(questionId)
                                );

                                ps.addBatch();
                            }

                            ps.executeBatch();
                        }

                        // =========================
                        // SAVE SKILL RESULT
                        // =========================

                        String insertResult = """
                            INSERT INTO skill_results
                            (assessment_id, skill_id,
                             score, total_questions, percentage)
                            VALUES (?, ?, ?, ?, ?)
                            """;

                        try (PreparedStatement ps =
                                con.prepareStatement(insertResult)) {

                            ps.setInt(1, assessmentId);
                            ps.setInt(2, skillId);
                            ps.setInt(3, score);
                            ps.setInt(4, totalQuestions);
                            ps.setDouble(5, percentage);

                            ps.executeUpdate();
                        }

                        con.commit();

                        String response =
                            "{\"message\":\"Assessment submitted successfully\","
                            + "\"assessment_id\":" + assessmentId + ","
                            + "\"score\":" + score + ","
                            + "\"total_questions\":" + totalQuestions + ","
                            + "\"percentage\":"
                            + String.format(
                                Locale.US, "%.2f", percentage
                            ) + "}";

                        sendResponse(exchange, 200, response);

                    } catch (Exception e) {

                        con.rollback();
                        throw e;

                    } finally {

                        con.setAutoCommit(true);
                    }
                }

            } catch (IllegalArgumentException e) {

                sendResponse(exchange, 400,
                    "{\"message\":\""
                    + escape(e.getMessage())
                    + "\"}");

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"message\":\"Unable to submit assessment\"}");
            }
        });
        System.out.println(
            "Assessment Server running at http://localhost:8082"
        );
    }


    // =========================
    // CORS
    // =========================

    private static void addCorsHeaders(
            HttpExchange exchange) {

        exchange.getResponseHeaders().add(
            "Access-Control-Allow-Origin", "*"
        );

        exchange.getResponseHeaders().add(
            "Access-Control-Allow-Methods",
            "GET, POST, OPTIONS"
        );

        exchange.getResponseHeaders().add(
            "Access-Control-Allow-Headers",
            "Content-Type"
        );
    }


    // =========================
    // FORM PARAMETERS
    // =========================

    private static Map<String, String> parseForm(
            String data)
            throws UnsupportedEncodingException {

        Map<String, String> params = new HashMap<>();

        if (data == null || data.isEmpty()) {
            return params;
        }

        for (String field : data.split("&")) {

            String[] pair = field.split("=", 2);

            if (pair.length == 2) {

                String key = URLDecoder.decode(
                    pair[0], StandardCharsets.UTF_8
                );

                String value = URLDecoder.decode(
                    pair[1], StandardCharsets.UTF_8
                );

                params.put(key, value);
            }
        }

        return params;
    }


    // =========================
    // JSON ESCAPING
    // =========================

    private static String escape(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\b", "\\b")
                    .replace("\f", "\\f")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
    }


    // =========================
    // SEND RESPONSE
    // =========================

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String response)
            throws IOException {

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        byte[] bytes =
            response.getBytes(StandardCharsets.UTF_8);

        exchange.sendResponseHeaders(
            status, bytes.length
        );

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}