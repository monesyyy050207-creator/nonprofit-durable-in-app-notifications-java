package org.example.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class InfraiClient {
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json;
    private final String baseUrl;
    private final String key;

    public InfraiClient(ObjectMapper json, @Value("${infrai.base-url}") String baseUrl) {
        this.json = json;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.key = System.getenv("INFRAI_API_KEY");
        if (key == null || key.isBlank()) throw new IllegalStateException("Set INFRAI_API_KEY");
    }

    public JsonNode post(String path, Object body, String requestId) throws Exception {
        String content = json.writeValueAsString(body);
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", requestId)
                    .method("POST", HttpRequest.BodyPublishers.ofString(content)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode envelope = json.readTree(response.body());
            if (response.statusCode() == 429 && attempt < 3) {
                long delay = response.headers().firstValue("Retry-After").map(InfraiClient::retrySeconds)
                        .orElse(1L << attempt);
                Thread.sleep(Math.max(1, delay) * 1000);
                continue;
            }
            if (!envelope.path("ok").asBoolean(false)) {
                JsonNode error = envelope.path("error");
                throw new ApiError(response.statusCode(), error.path("code").asText("REQUEST_REJECTED"), error.toString());
            }
            if (response.statusCode() >= 500) throw new IllegalStateException("Remote request failed: " + response.statusCode());
            return envelope.path("data");
        }
        throw new IllegalStateException("Retry budget exhausted");
    }

    private static long retrySeconds(String value) {
        try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return 1; }
    }

    public static class ApiError extends RuntimeException {
        public final int status;
        public final String code;
        ApiError(int status, String code, String details) {
            super(details); this.status = status; this.code = code;
        }
    }
}
