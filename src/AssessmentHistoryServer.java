
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class AssessmentHistoryServer {

    public static void register(HttpServer server) {
        server.createContext("/history", exchange -> {

            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Origin", "*"
            );

            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Methods", "GET, OPTIONS"
            );

            exchange.getResponseHeaders().set(
                "Access-Control-Allow-Headers", "Content-Type"
            );

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if (!exchange.getRequestMethod().equals("GET")) {
                sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
                return;
            }

            try {
                String query = exchange.getRequestURI().getRawQuery();

                String studentId = null;

                if (query != null) {
                    for (String param : query.split("&")) {
                        String[] parts = param.split("=", 2);

                        if (parts.length == 2 &&
                            parts[0].equals("studentId")) {

                            studentId = URLDecoder.decode(
                                parts[1], StandardCharsets.UTF_8
                            );
                        }
                    }
                }

                if (studentId == null || studentId.isEmpty()) {
                    sendResponse(exchange, 400,
                        "{\"message\":\"Student ID is required\"}");
                    return;
                }

                int id = Integer.parseInt(studentId);

                String sql =
                    "SELECT a.assessment_id, s.skill_name, " +
                    "a.assessment_date, a.total_questions, " +
                    "a.total_score, sr.percentage " +
                    "FROM assessments a " +
                    "JOIN skill_results sr " +
                    "ON a.assessment_id = sr.assessment_id " +
                    "JOIN skills s ON sr.skill_id = s.skill_id " +
                    "WHERE a.student_id = ? " +
                    "ORDER BY a.assessment_date DESC, " +
                    "a.assessment_id DESC";

                StringBuilder json = new StringBuilder();
                json.append("{\"history\":[");

                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setInt(1, id);

                    try (ResultSet rs = ps.executeQuery()) {

                        boolean first = true;

                        while (rs.next()) {

                            if (!first) {
                                json.append(",");
                            }

                            first = false;

                            json.append("{");

                            json.append("\"assessment_id\":")
                                .append(rs.getInt("assessment_id"))
                                .append(",");

                            json.append("\"skill_name\":\"")
                                .append(escape(rs.getString("skill_name")))
                                .append("\",");

                            json.append("\"assessment_date\":\"")
                                .append(escape(
                                    rs.getTimestamp("assessment_date")
                                      .toString()
                                ))
                                .append("\",");

                            json.append("\"total_questions\":")
                                .append(rs.getInt("total_questions"))
                                .append(",");

                            json.append("\"total_score\":")
                                .append(rs.getInt("total_score"))
                                .append(",");

                            json.append("\"percentage\":")
                                .append(rs.getBigDecimal("percentage"));

                            json.append("}");
                        }
                    }
                }

                json.append("]}");

                sendResponse(exchange, 200, json.toString());

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"message\":\"Unable to load assessment history\"}");
            }
        });

        System.out.println(
            "Assessment History Server started on port 8084"
        );
    }

    private static String escape(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r");
    }

    private static void sendResponse(
        HttpExchange exchange, int status, String response
    ) throws IOException {

        exchange.getResponseHeaders().set(
            "Content-Type", "application/json; charset=UTF-8"
        );

        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
