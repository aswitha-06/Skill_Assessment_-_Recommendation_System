import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;

public class UnifiedServer {

    public static void main(String[] args) throws Exception {

        String portValue = System.getenv("PORT");

        int port = (portValue == null || portValue.isBlank())
                ? 8080
                : Integer.parseInt(portValue);

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0
        );

        RegistrationServer.register(server);
        LoginServer.register(server);
        AssessmentServer.register(server);
        RecommendationServer.register(server);
        AssessmentHistoryServer.register(server);
        PerformanceServer.register(server);
        AssessmentReviewServer.register(server);
        ChangePasswordServer.register(server);
        AdminServer.register(server);

        server.setExecutor(null);
        server.start();

        System.out.println(
                "Skill Assessment System running on port " + port
        );
    }
}