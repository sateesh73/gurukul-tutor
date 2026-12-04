import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

public class MockRocketChatServer {

    private static final AtomicInteger ROOM_SEQ = new AtomicInteger(1);

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(3001), 0);

        server.createContext("/api/v1/info", exchange ->
                respond(exchange, 200, "{\"success\":true,\"version\":\"test-mock\"}"));

        server.createContext("/api/v1/users.create", exchange ->
                respond(exchange, 200, "{\"success\":true,\"user\":{\"_id\":\"rc-u1\"}}"));

        server.createContext("/api/v1/users.createToken", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String user = extractJsonField(body, "username", "user");
            respond(exchange, 200,
                    "{\"success\":true,\"data\":{\"userId\":\"rc-" + user + "\",\"authToken\":\"rc-token-" + user + "\"}}");
        });

        server.createContext("/api/v1/groups.create", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String name = extractJsonField(body, "name", "group");
            String id = "rc-grp-" + ROOM_SEQ.getAndIncrement();
            respond(exchange, 200,
                    "{\"success\":true,\"group\":{\"_id\":\"" + id + "\",\"name\":\"" + name + "\"}}");
        });

        server.createContext("/api/v1/chat.postMessage", exchange ->
                respond(exchange, 200, "{\"success\":true}"));

        server.start();
        Thread.currentThread().join();
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String extractJsonField(String json, String key, String fallback) {
        String marker = "\"" + key + "\":\"";
        int idx = json.indexOf(marker);
        if (idx < 0) return fallback;
        int start = idx + marker.length();
        int end = json.indexOf('"', start);
        return end > start ? json.substring(start, end) : fallback;
    }
}
