package de.acme.speclab.webhook;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.events.DecisionsChanged;
import de.acme.speclab.shared.events.WorkItemCreated;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Prüft den Weg Ereignis → Listener → webhook_delivery in der Datenbank. Der Versand selbst ist im Relay
// und wird in WebhookSenderTest gegen einen lokalen Server geprüft.
@SpringBootTest
@Import(TestcontainersConfig.class)
class WebhookDeliveryIntegrationTest {

    @Autowired ApplicationEventPublisher events;
    @Autowired JdbcTemplate jdbc;

    private final UUID subscription = UUID.randomUUID();
    private final UUID disabled = UUID.randomUUID();

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM webhook_subscription WHERE id IN (?, ?)", subscription, disabled);
    }

    private void subscribe(UUID id, boolean enabled, String types) {
        jdbc.update("INSERT INTO webhook_subscription(id,name,url,secret_enc,event_types,enabled,created_by) "
                + "VALUES(?,?,?,?,CAST(? AS jsonb),?,?)",
                id, "int-test", "https://93.184.216.34/hook", "unused-in-this-test", types, enabled, "test");
    }

    private List<Map<String, Object>> deliveriesFor(UUID id) {
        return jdbc.queryForList("SELECT event_type, status, body::text AS body FROM webhook_delivery WHERE subscription_id = ?", id);
    }

    @Test void matchingEventIsQueuedForSubscribedType() {
        subscribe(subscription, true, "[\"work-item.created\"]");

        events.publishEvent(new WorkItemCreated(UUID.randomUUID(), "SPEC-1", "feature", "paul"));

        List<Map<String, Object>> rows = deliveriesFor(subscription);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("event_type")).isEqualTo("work-item.created");
        assertThat(rows.get(0).get("status")).isEqualTo("PENDING");
        assertThat((String) rows.get(0).get("body")).contains("\"type\"", "work-item.created", "SPEC-1");
    }

    @Test void eventOfOtherTypeIsNotQueued() {
        subscribe(subscription, true, "[\"work-item.created\"]");

        events.publishEvent(new DecisionsChanged(UUID.randomUUID()));

        assertThat(deliveriesFor(subscription)).isEmpty();
    }

    @Test void disabledSubscriptionIsNotQueued() {
        subscribe(disabled, false, "[\"work-item.created\"]");

        events.publishEvent(new WorkItemCreated(UUID.randomUUID(), "SPEC-2", "feature", "paul"));

        assertThat(deliveriesFor(disabled)).isEmpty();
    }
}
