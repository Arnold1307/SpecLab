package de.acme.speclab.webhook.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.DecisionsChanged;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.shared.events.SpecReleased;
import de.acme.speclab.shared.events.SpecSubmitted;
import de.acme.speclab.shared.events.StageChanged;
import de.acme.speclab.shared.events.WorkItemCreated;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Reiht pro passendem Abo eine Zustellung ein. Läuft synchron in der Transaktion des auslösenden Vorgangs:
 * Wird die Änderung zurückgerollt, verschwindet auch die Zustellung. Der Versand passiert im Relay.
 */
@Component
class WebhookEventListener {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcClient db;

    WebhookEventListener(JdbcClient db) {
        this.db = db;
    }

    @EventListener
    public void on(WorkItemCreated event) {
        enqueue(WebhookEventType.WORK_ITEM_CREATED, event);
    }

    @EventListener
    public void on(StageChanged event) {
        enqueue(WebhookEventType.STAGE_CHANGED, event);
    }

    @EventListener
    public void on(SpecSubmitted event) {
        enqueue(WebhookEventType.SPEC_SUBMITTED, event);
    }

    @EventListener
    public void on(SpecApproved event) {
        enqueue(WebhookEventType.SPEC_APPROVED, event);
    }

    @EventListener
    public void on(SpecReleased event) {
        enqueue(WebhookEventType.SPEC_RELEASED, event);
    }

    @EventListener
    public void on(ChangesRequested event) {
        enqueue(WebhookEventType.CHANGES_REQUESTED, event);
    }

    @EventListener
    public void on(DecisionsChanged event) {
        enqueue(WebhookEventType.DECISIONS_CHANGED, event);
    }

    void enqueue(String type, Object data) {
        List<UUID> subscriptions = db.sql("SELECT id FROM webhook_subscription s WHERE s.enabled AND EXISTS "
                        + "(SELECT 1 FROM jsonb_array_elements_text(s.event_types) t WHERE t = :type)")
                .param("type", type)
                .query(UUID.class)
                .list();
        if (subscriptions.isEmpty()) {
            return;
        }
        String body = body(type, data);
        for (UUID subscription : subscriptions) {
            db.sql("INSERT INTO webhook_delivery(id,subscription_id,event_type,body,status,next_attempt_at,created_at,updated_at) "
                            + "VALUES(:id,:sub,:type,CAST(:body AS jsonb),'PENDING',now(),now(),now())")
                    .param("id", UUID.randomUUID())
                    .param("sub", subscription)
                    .param("type", type)
                    .param("body", body)
                    .update();
        }
    }

    /** Einheitliche Hülle: Typ, Zeitpunkt und die Ereignisdaten unverändert. */
    String body(String type, Object data) {
        try {
            return JSON.writeValueAsString(Map.of("type", type, "occurredAt", Instant.now().toString(), "data", data));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Webhook-Nutzlast ließ sich nicht serialisieren", e);
        }
    }
}
