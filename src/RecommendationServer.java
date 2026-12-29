
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;

public class RecommendationServer {

    public static void register(HttpServer server) {

        server.createContext("/recommendations", exchange -> {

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
                exchange.close();
                return;
            }

            if (!exchange.getRequestMethod().equals("GET")) {
                sendResponse(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
                return;
            }

            try {

                Map<String, String> params = parseQuery(
                    exchange.getRequestURI().getRawQuery()
                );

                String skill = params.get("skill");
                String studentIdText = params.get("studentId");

                if (skill == null || studentIdText == null) {
                    sendResponse(exchange, 400,
                        "{\"message\":\"Skill and studentId are required\"}");
                    return;
                }

                int studentId = Integer.parseInt(studentIdText);

                String sql =
                    "SELECT DISTINCT q.topic " +
                    "FROM assessments a " +
                    "JOIN skill_results sr " +
                    "ON a.assessment_id = sr.assessment_id " +
                    "JOIN skills s ON sr.skill_id = s.skill_id " +
                    "JOIN assessment_answers aa " +
                    "ON a.assessment_id = aa.assessment_id " +
                    "JOIN questions q ON aa.question_id = q.question_id " +
                    "WHERE a.assessment_id = ( " +
                    "   SELECT a2.assessment_id " +
                    "   FROM assessments a2 " +
                    "   JOIN skill_results sr2 " +
                    "   ON a2.assessment_id = sr2.assessment_id " +
                    "   JOIN skills s2 ON sr2.skill_id = s2.skill_id " +
                    "   WHERE a2.student_id = ? " +
                    "   AND s2.skill_name = ? " +
                    "   ORDER BY a2.assessment_date DESC, " +
                    "   a2.assessment_id DESC LIMIT 1 " +
                    ") " +
                    "AND aa.is_correct = FALSE " +
                    "AND q.topic IS NOT NULL " +
                    "ORDER BY q.topic";

                StringBuilder json = new StringBuilder();

                json.append("{\"recommendations\":[");

                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setInt(1, studentId);
                    ps.setString(2, skill);

                    try (ResultSet rs = ps.executeQuery()) {

                        boolean first = true;

                        while (rs.next()) {

                            if (!first) {
                                json.append(",");
                            }

                            String topic = rs.getString("topic");

                            json.append("{");

                            json.append("\"topic\":\"")
                                .append(escape(topic))
                                .append("\",");

                            json.append("\"description\":\"")
                                .append(escape(
                                    "You answered a question from this topic incorrectly. Review and practice " +
                                    topic + "."
                                ))
                                .append("\"");

                            json.append("}");

                            first = false;
                        }
                    }
                }

                json.append("]}");

                sendResponse(exchange, 200, json.toString());

            } catch (NumberFormatException e) {

                sendResponse(exchange, 400,
                    "{\"message\":\"Invalid student ID\"}");

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"message\":\"Unable to fetch recommendations\"}");
            }
        });
        System.out.println(
            "Recommendation Server running at http://localhost:8083"
        );
    }

    private static Map<String, String> parseQuery(String query) {

        Map<String, String> params = new HashMap<>();

        if (query == null) {
            return params;
        }

        for (String pair : query.split("&")) {

            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                parts[0], StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8)
                : "";

            params.put(key, value);
        }

        return params;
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

        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type", "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, bytes.length);

        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
