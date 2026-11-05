package org.example.notify;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
    private final InfraiClient client;
    private final String queue;
    public NotificationService(InfraiClient client, @Value("${notifications.queue}") String queue) {
        this.client = client;
        this.queue = queue;
    }

    public record Notice(String notificationId, String userId, String kind, String reference, String text) {}
    public record Delivery(String notificationId, String channel, String event, Map<String, String> data) {}

    public static Delivery route(Notice notice) {
        if (notice == null || blank(notice.notificationId()) || blank(notice.userId()) ||
                blank(notice.reference()) || blank(notice.text())) throw new IllegalArgumentException("Missing notice fields");
        String event = switch (notice.kind()) {
            case "donor_receipt" -> "donor.receipt.ready";
            case "volunteer_reminder" -> "volunteer.shift.reminder";
            case "campaign_report" -> "campaign.report.ready";
            default -> throw new IllegalArgumentException("Unknown notice kind");
        };
        return new Delivery(notice.notificationId(), "nonprofit-user-" + notice.userId(), event,
                Map.of("notificationId", notice.notificationId(), "reference", notice.reference(), "text", notice.text()));
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }

    public Delivery enqueue(Notice notice) throws Exception {
        Delivery delivery = route(notice);
        client.post("/v1/queue/publish", Map.of("queue", queue, "payload", delivery), delivery.notificationId());
        return delivery;
    }

    public int drain(int maxMessages, int visibilityTimeout) throws Exception {
        JsonNode data = client.post("/v1/queue/consume",
                Map.of("queue", queue, "max_messages", maxMessages, "visibility_timeout", visibilityTimeout),
                java.util.UUID.randomUUID().toString());
        JsonNode messages = data.isArray() ? data : data.path("messages");
        if (!messages.isArray()) throw new IllegalStateException("Expected messages array");
        int count = 0;
        for (JsonNode message : messages) {
            JsonNode payload = message.path("payload");
            String notificationId = payload.path("notificationId").asText();
            if (notificationId.isBlank()) throw new IllegalStateException("Missing notificationId");
            client.post("/v1/realtime/publish", Map.of(
                    "channel", payload.path("channel").asText(), "event", payload.path("event").asText(),
                    "data", payload.path("data")), notificationId);
            count++;
        }
        return count;
    }
}
