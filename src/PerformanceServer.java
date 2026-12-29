
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

public class PerformanceServer {

    public static void register(HttpServer server) {


        // Existing average performance endpoint
        server.createContext("/performance", exchange -> {

            exchange.getResponseHeaders().add(
                "Access-Control-Allow-Origin", "*"
            );

            try {

                String studentId = getStudentId(exchange);

                if (studentId == null || studentId.isEmpty()) {
                    sendResponse(exchange, 400,
                        "{\"error\":\"Student ID is required\"}");
                    return;
                }

                String sql =
                    "SELECT s.skill_name, " +
                    "ROUND(AVG(sr.percentage), 2) AS average_percentage " +
                    "FROM assessments a " +
                    "JOIN skill_results sr " +
                    "ON a.assessment_id = sr.assessment_id " +
                    "JOIN skills s ON sr.skill_id = s.skill_id " +
                    "WHERE a.student_id = ? " +
                    "GROUP BY s.skill_id, s.skill_name " +
                    "ORDER BY s.skill_id";

                StringBuilder json = new StringBuilder();
                json.append("{\"performance\":[");

                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setInt(1, Integer.parseInt(studentId));

                    try (ResultSet rs = ps.executeQuery()) {

                        boolean first = true;

                        while (rs.next()) {

                            if (!first) {
                                json.append(",");
                            }

                            json.append("{");
                            json.append("\"skill_name\":\"")
                                .append(rs.getString("skill_name"))
                                .append("\",");
                            json.append("\"average_percentage\":")
                                .append(rs.getDouble("average_percentage"));
                            json.append("}");

                            first = false;
                        }
                    }
                }

                json.append("]}");

                sendResponse(exchange, 200, json.toString());

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"error\":\"Unable to fetch performance\"}");
            }
        });

        // New progress comparison endpoint
        server.createContext("/progress", exchange -> {

            exchange.getResponseHeaders().add(
                "Access-Control-Allow-Origin", "*"
            );

            try {

                String studentId = getStudentId(exchange);

                if (studentId == null || studentId.isEmpty()) {
                    sendResponse(exchange, 400,
                        "{\"error\":\"Student ID is required\"}");
                    return;
                }

                String sql = """
                    SELECT skill_name, percentage, attempt_number
                    FROM (
                        SELECT s.skill_name,
                               sr.percentage,
                               ROW_NUMBER() OVER (
                                   PARTITION BY s.skill_id
                                   ORDER BY a.assessment_id DESC
                               ) AS attempt_number
                        FROM assessments a
                        JOIN skill_results sr
                            ON a.assessment_id = sr.assessment_id
                        JOIN skills s
                            ON sr.skill_id = s.skill_id
                        WHERE a.student_id = ?
                    ) AS ranked_attempts
                    WHERE attempt_number <= 2
                    ORDER BY skill_name, attempt_number
                    """;

                StringBuilder json = new StringBuilder();
                json.append("{\"progress\":[");

                try (Connection con = DBConnection.getConnection();
                     PreparedStatement ps = con.prepareStatement(sql)) {

                    ps.setInt(1, Integer.parseInt(studentId));

                    try (ResultSet rs = ps.executeQuery()) {

                        String currentSkill = "";
                        double latest = 0;
                        double previous = 0;
                        boolean hasPrevious = false;
                        boolean first = true;

                        while (rs.next()) {

                            String skill =
                                rs.getString("skill_name");

                            double percentage =
                                rs.getDouble("percentage");

                            int attempt =
                                rs.getInt("attempt_number");

                            if (!skill.equals(currentSkill)) {

                                if (!currentSkill.isEmpty()) {

                                    if (!first) {
                                        json.append(",");
                                    }

                                    appendProgress(
                                        json, currentSkill,
                                        latest, previous,
                                        hasPrevious
                                    );

                                    first = false;
                                }

                                currentSkill = skill;
                                latest = 0;
                                previous = 0;
                                hasPrevious = false;
                            }

                            if (attempt == 1) {
                                latest = percentage;
                            } else if (attempt == 2) {
                                previous = percentage;
                                hasPrevious = true;
                            }
                        }

                        if (!currentSkill.isEmpty()) {

                            if (!first) {
                                json.append(",");
                            }

                            appendProgress(
                                json, currentSkill,
                                latest, previous,
                                hasPrevious
                            );
                        }
                    }
                }

                json.append("]}");

                sendResponse(exchange, 200, json.toString());

            } catch (Exception e) {

                e.printStackTrace();

                sendResponse(exchange, 500,
                    "{\"error\":\"Unable to fetch progress\"}");
            }
        });
        System.out.println(
            "Performance Server started on port 8085"
        );
    }

    private static void appendProgress(
        StringBuilder json,
        String skill,
        double latest,
        double previous,
        boolean hasPrevious
    ) {

        json.append("{");

        json.append("\"skill_name\":\"")
            .append(skill)
            .append("\",");

        json.append("\"latest_percentage\":")
            .append(latest)
            .append(",");

        if (hasPrevious) {

            json.append("\"previous_percentage\":")
                .append(previous)
                .append(",");

            json.append("\"difference\":")
                .append(Math.round(
                    (latest - previous) * 100.0
                ) / 100.0);

        } else {

            json.append("\"previous_percentage\":null,");
            json.append("\"difference\":null");
        }

        json.append("}");
    }

    private static String getStudentId(
        HttpExchange exchange
    ) {

        String query =
            exchange.getRequestURI().getQuery();

        if (query != null) {

            for (String param : query.split("&")) {

                String[] pair = param.split("=", 2);

                if (pair.length == 2 &&
                    pair[0].equals("studentId")) {

                    return URLDecoder.decode(
                        pair[1], StandardCharsets.UTF_8
                    );
                }
            }
        }

        return null;
    }

    private static void sendResponse(
        HttpExchange exchange,
        int status,
        String response
    ) throws IOException {

        byte[] bytes =
            response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type", "application/json"
        );

        exchange.sendResponseHeaders(
            status, bytes.length
        );

        try (OutputStream os =
            exchange.getResponseBody()) {

            os.write(bytes);
        }
    }
}
