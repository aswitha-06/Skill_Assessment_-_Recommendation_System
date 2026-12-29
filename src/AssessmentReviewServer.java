import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;

public class AssessmentReviewServer {

    public static void register(HttpServer server) {

        server.createContext("/review", exchange -> {

            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Origin", "*"
            );

            // Handle OPTIONS request
            if ("OPTIONS".equals(
                    exchange.getRequestMethod())) {

                exchange.getResponseHeaders().set(
                    "Access-Control-Allow-Methods",
                    "GET, OPTIONS"
                );

                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }

            // Allow only GET request
            if (!"GET".equals(
                    exchange.getRequestMethod())) {

                sendResponse(
                    exchange,
                    405,
                    "{\"error\":\"Method not allowed\"}"
                );

                return;
            }

            try {

                String assessmentId = null;
                String studentId = null;

                String query =
                    exchange.getRequestURI().getRawQuery();

                // Read request parameters
                if (query != null) {

                    for (String param : query.split("&")) {

                        String[] pair = param.split("=", 2);

                        if (pair.length == 2) {

                            String value = URLDecoder.decode(
                                pair[1],
                                StandardCharsets.UTF_8
                            );

                            if ("assessmentId".equals(pair[0])) {
                                assessmentId = value;
                            }

                            if ("studentId".equals(pair[0])) {
                                studentId = value;
                            }
                        }
                    }
                }

                // Validate parameters
                if (assessmentId == null ||
                    studentId == null ||
                    assessmentId.isEmpty() ||
                    studentId.isEmpty()) {

                    sendResponse(
                        exchange,
                        400,
                        "{\"error\":\"Assessment ID and Student ID are required\"}"
                    );

                    return;
                }

                int assessment;
                int student;

                try {

                    assessment =
                        Integer.parseInt(assessmentId);

                    student =
                        Integer.parseInt(studentId);

                    if (assessment <= 0 || student <= 0) {
                        throw new NumberFormatException();
                    }

                } catch (NumberFormatException e) {

                    sendResponse(
                        exchange,
                        400,
                        "{\"error\":\"Invalid ID\"}"
                    );

                    return;
                }

                // ==================================
                // 1. ASSESSMENT REVIEW QUERY
                // ==================================

                String reviewSql =
                    "SELECT " +
                    "q.question_text, " +
                    "aa.selected_option, " +
                    "q.correct_option, " +
                    "aa.is_correct, " +
                    "q.option_a, " +
                    "q.option_b, " +
                    "q.option_c, " +
                    "q.option_d " +
                    "FROM assessment_answers aa " +
                    "JOIN questions q " +
                    "ON aa.question_id = q.question_id " +
                    "JOIN assessments a " +
                    "ON aa.assessment_id = a.assessment_id " +
                    "WHERE a.assessment_id = ? " +
                    "AND a.student_id = ? " +
                    "ORDER BY q.question_id";

                // ==================================
                // 2. TOPIC-WISE PERFORMANCE QUERY
                // ==================================

                String topicSql =
                    "SELECT " +
                    "q.topic, " +

                    "COUNT(*) AS total_questions, " +

                    "SUM(CASE " +
                    "WHEN aa.selected_option IS NOT NULL " +
                    "AND aa.selected_option <> '' " +
                    "THEN 1 ELSE 0 END) AS attempted, " +

                    "SUM(CASE " +
                    "WHEN aa.selected_option IS NULL " +
                    "OR aa.selected_option = '' " +
                    "THEN 1 ELSE 0 END) AS unanswered, " +

                    "SUM(CASE " +
                    "WHEN aa.is_correct = 1 " +
                    "THEN 1 ELSE 0 END) AS correct_answers, " +

                    "SUM(CASE " +
                    "WHEN aa.is_correct = 0 " +
                    "AND aa.selected_option IS NOT NULL " +
                    "AND aa.selected_option <> '' " +
                    "THEN 1 ELSE 0 END) AS incorrect_answers, " +

                    "ROUND(100.0 * " +

                    "SUM(CASE " +
                    "WHEN aa.is_correct = 1 " +
                    "THEN 1 ELSE 0 END) " +

                    "/ COUNT(*), 2) AS accuracy " +

                    "FROM assessment_answers aa " +

                    "JOIN questions q " +
                    "ON aa.question_id = q.question_id " +

                    "JOIN assessments a " +
                    "ON aa.assessment_id = a.assessment_id " +

                    "WHERE a.assessment_id = ? " +
                    "AND a.student_id = ? " +

                    "GROUP BY q.topic " +

                    "ORDER BY accuracy ASC, q.topic ASC";

                StringBuilder json =
                    new StringBuilder("{\"review\":[");

                try (Connection con =
                        DBConnection.getConnection()) {

                    // ==============================
                    // FETCH ASSESSMENT REVIEW
                    // ==============================

                    try (PreparedStatement ps =
                            con.prepareStatement(reviewSql)) {

                        ps.setInt(1, assessment);
                        ps.setInt(2, student);

                        try (ResultSet rs =
                                ps.executeQuery()) {

                            boolean first = true;

                            while (rs.next()) {

                                if (!first) {
                                    json.append(",");
                                }

                                String selectedOption =
                                    rs.getString(
                                        "selected_option"
                                    );

                                boolean notAnswered =
                                    selectedOption == null ||
                                    selectedOption.isBlank();

                                boolean isCorrect =
                                    rs.getBoolean("is_correct");

                                json.append("{");

                                field(
                                    json,
                                    "question",
                                    rs.getString("question_text")
                                );

                                json.append(",");

                                // Display unanswered questions
                                field(
                                    json,
                                    "selected_option",
                                    notAnswered
                                        ? "Not Answered"
                                        : selectedOption
                                );

                                json.append(",");

                                field(
                                    json,
                                    "correct_option",
                                    rs.getString("correct_option")
                                );

                                json.append(",");

                                json.append("\"is_correct\":")
                                    .append(isCorrect);

                                json.append(",");

                                // Additional status field
                                String status;

                                if (notAnswered) {
                                    status = "Unanswered";

                                } else if (isCorrect) {
                                    status = "Correct";

                                } else {
                                    status = "Incorrect";
                                }

                                field(json, "status", status);

                                json.append(",");

                                field(
                                    json,
                                    "option_a",
                                    rs.getString("option_a")
                                );

                                json.append(",");

                                field(
                                    json,
                                    "option_b",
                                    rs.getString("option_b")
                                );

                                json.append(",");

                                field(
                                    json,
                                    "option_c",
                                    rs.getString("option_c")
                                );

                                json.append(",");

                                field(
                                    json,
                                    "option_d",
                                    rs.getString("option_d")
                                );

                                json.append("}");

                                first = false;
                            }
                        }
                    }

                    // ==============================
                    // FETCH TOPIC-WISE PERFORMANCE
                    // ==============================

                    json.append("],\"topicPerformance\":[");

                    try (PreparedStatement ps =
                            con.prepareStatement(topicSql)) {

                        ps.setInt(1, assessment);
                        ps.setInt(2, student);

                        try (ResultSet rs =
                                ps.executeQuery()) {

                            boolean first = true;

                            while (rs.next()) {

                                if (!first) {
                                    json.append(",");
                                }

                                int total =
                                    rs.getInt("total_questions");

                                int attempted =
                                    rs.getInt("attempted");

                                int unanswered =
                                    rs.getInt("unanswered");

                                int correct =
                                    rs.getInt("correct_answers");

                                int incorrect =
                                    rs.getInt("incorrect_answers");

                                double accuracy =
                                    rs.getDouble("accuracy");

                                json.append("{");

                                field(
                                    json,
                                    "topic",
                                    rs.getString("topic")
                                );

                                json.append(",");

                                json.append("\"total_questions\":")
                                    .append(total);

                                json.append(",");

                                json.append("\"attempted\":")
                                    .append(attempted);

                                json.append(",");

                                json.append("\"unanswered\":")
                                    .append(unanswered);

                                json.append(",");

                                json.append("\"correct_answers\":")
                                    .append(correct);

                                json.append(",");

                                json.append("\"incorrect_answers\":")
                                    .append(incorrect);

                                json.append(",");

                                json.append("\"accuracy\":")
                                    .append(accuracy);

                                json.append("}");

                                first = false;
                            }
                        }
                    }
                }

                json.append("]}");

                sendResponse(
                    exchange,
                    200,
                    json.toString()
                );

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(
                    exchange,
                    500,
                    "{\"error\":\"Unable to load assessment review\"}"
                );
            }
        });

        System.out.println(
            "Assessment Review Server started on port 8086"
        );
    }

    // ==========================================
    // JSON FIELD HELPER
    // ==========================================

    private static void field(
            StringBuilder json,
            String key,
            String value) {

        json.append("\"")
            .append(key)
            .append("\":");

        if (value == null) {

            json.append("null");

        } else {

            json.append("\"")
                .append(escape(value))
                .append("\"");
        }
    }

    // ==========================================
    // ESCAPE JSON SPECIAL CHARACTERS
    // ==========================================

    private static String escape(String value) {

        StringBuilder out = new StringBuilder();

        for (int i = 0; i < value.length(); i++) {

            char c = value.charAt(i);

            switch (c) {

                case '"':
                    out.append("\\\"");
                    break;

                case '\\':
                    out.append("\\\\");
                    break;

                case '\b':
                    out.append("\\b");
                    break;

                case '\f':
                    out.append("\\f");
                    break;

                case '\n':
                    out.append("\\n");
                    break;

                case '\r':
                    out.append("\\r");
                    break;

                case '\t':
                    out.append("\\t");
                    break;

                default:

                    if (c < 32) {

                        out.append(
                            String.format(
                                "\\u%04x", (int) c
                            )
                        );

                    } else {

                        out.append(c);
                    }
            }
        }

        return out.toString();
    }

    // ==========================================
    // SEND HTTP RESPONSE
    // ==========================================

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String response) throws IOException {

        byte[] bytes =
            response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(
            status,
            bytes.length
        );

        try (OutputStream os =
                exchange.getResponseBody()) {

            os.write(bytes);
        }
    }
}