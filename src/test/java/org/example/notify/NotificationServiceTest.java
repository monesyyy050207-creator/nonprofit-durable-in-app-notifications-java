package org.example.notify;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

class NotificationServiceTest {
    @Test void usesConfiguredQueueForPublishAndConsume() throws Exception {
        InfraiClient client = mock(InfraiClient.class, withSettings().mockMaker("mock-maker-subclass"));
        NotificationService service = new NotificationService(client, "test-notifications");
        var notice = new NotificationService.Notice("notice-42", "member-7", "donor_receipt", "record-19", "Ready");
        var delivery = service.enqueue(notice);
        verify(client).post("/v1/queue/publish", Map.of("queue", "test-notifications", "payload", delivery), "notice-42");
        when(client.post(eq("/v1/queue/consume"), any(), anyString()))
                .thenReturn(new ObjectMapper().readTree("{\"messages\":[]}"));
        assertEquals(0, service.drain(5, 30));
        verify(client).post(eq("/v1/queue/consume"),
                eq(Map.of("queue", "test-notifications", "max_messages", 5, "visibility_timeout", 30)), anyString());
    }
    @Test void routesEachBusinessEventToItsUsersChannel() {
        for (String kind : new String[] {"donor_receipt", "volunteer_reminder", "campaign_report"}) {
            var delivery = NotificationService.route(new NotificationService.Notice(
                    "notice-42", "member-7", kind, "record-19", "Your update is ready"));
            assertEquals("nonprofit-user-member-7", delivery.channel());
            assertEquals("notice-42", delivery.data().get("notificationId"));
            assertTrue(delivery.event().contains(kind.equals("donor_receipt") ? "receipt" :
                    kind.equals("volunteer_reminder") ? "reminder" : "report"));
        }
        assertThrows(IllegalArgumentException.class, () -> NotificationService.route(
                new NotificationService.Notice("notice-42", "member-7", "other", "record-19", "text")));
    }
}
