package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.spec.application.ActorHandoffProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Instant;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Durable SpecLab to ACTOR relay. Queue writes join the export transaction; network calls run later. */
@Component
public class ActorHandoffOutbox {
    private static final Logger log = LoggerFactory.getLogger(ActorHandoffOutbox.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final JdbcClient db;
    private final ActorHandoffProperties config;
    private final RestClient client;
    private final TransactionTemplate transactions;

    public ActorHandoffOutbox(JdbcClient db, ActorHandoffProperties config, PlatformTransactionManager transactionManager) {
        this.db = db;
        this.config = config;
        this.client = RestClient.builder().baseUrl(config.actorUrl() == null ? "http://localhost:8082" : config.actorUrl().toString()).build();
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public UUID enqueue(UUID specVersionId, String actor, String sha256, String markdown) {
        UUID eventId = UUID.randomUUID();
        db.sql("INSERT INTO actor_handoff_outbox(event_id,spec_version_id,actor,sha256,markdown,status,next_attempt_at) "
                + "VALUES(:id,:spec,:actor,:hash,:markdown,'PENDING',now())")
                .param("id", eventId).param("spec", specVersionId).param("actor", actor)
                .param("hash", sha256).param("markdown", markdown).update();
        return eventId;
    }

    @Scheduled(fixedDelayString = "${speclab.handoff.poll-interval:PT5S}")
    public void relay() {
        if (!config.enabled()) return;
        for (UUID id : claimBatch()) deliver(id);
    }

    protected List<UUID> claimBatch() {
        return transactions.execute(status -> db.sql("WITH picked AS (SELECT event_id FROM actor_handoff_outbox WHERE "
                + "(status='PENDING' AND next_attempt_at<=now()) OR (status='SENDING' AND updated_at<now()-interval '2 minutes') "
                + "ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT 10) "
                + "UPDATE actor_handoff_outbox o SET status='SENDING', attempts=attempts+1, updated_at=now() "
                + "FROM picked WHERE o.event_id=picked.event_id RETURNING o.event_id")
                .query(UUID.class).list());
    }

    private void deliver(UUID id) {
        Handoff item = db.sql("SELECT spec_version_id,markdown,attempts FROM actor_handoff_outbox WHERE event_id=:id")
                .param("id", id).query((rs, n) -> new Handoff(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3)))
                .single();
        try {
            String raw = client.post().uri("/api/v1/teams/{teamId}/specs/import", config.teamId())
                    .header("X-Actor-Handoff-Token", config.token())
                    .header("X-SDLC-Event-Id", id.toString())
                    .body(Map.of("markdown", item.markdown()))
                    .retrieve().body(String.class);
            JsonNode receipt = parseReceipt(raw, id);
            String receiptJson = toJson(receipt);
            if ("rejected".equals(receipt.path("status").asText())) {
                db.sql("UPDATE actor_handoff_outbox SET status='REJECTED',receiver_receipt=CAST(:receipt AS jsonb), "
                        + "last_error=:err,updated_at=now() WHERE event_id=:id")
                        .param("receipt", receiptJson).param("err", truncate(receipt.path("reason").asText()))
                        .param("id", id).update();
                return;
            }
            db.sql("UPDATE actor_handoff_outbox SET status='ACCEPTED',receiver_receipt=CAST(:receipt AS jsonb), "
                    + "updated_at=now(),last_error=NULL WHERE event_id=:id")
                    .param("receipt", receiptJson).param("id", id).update();
        } catch (RestClientResponseException ex) {
            String body = ex.getResponseBodyAsString();
            if (ex.getStatusCode().is4xxClientError() && ex.getStatusCode().value() != 429) {
                db.sql("UPDATE actor_handoff_outbox SET status='REJECTED',receiver_receipt=CAST(:receipt AS jsonb), "
                        + "last_error=:err,updated_at=now() WHERE event_id=:id")
                        .param("receipt", rejectionReceiptOrBody(body, id))
                        .param("err", truncate("HTTP " + ex.getStatusCode().value() + ": " + body))
                        .param("id", id).update();
            } else retry(id, item.attempts(), ex.toString());
        } catch (RuntimeException ex) {
            retry(id, item.attempts(), ex.toString());
        }
    }

    private void retry(UUID id, int attempts, String error) {
        if (attempts >= MAX_ATTEMPTS) {
            db.sql("UPDATE actor_handoff_outbox SET status='FAILED',last_error=:err,updated_at=now() WHERE event_id=:id")
                    .param("err", truncate(error)).param("id", id).update();
            log.error("ACTOR handoff {} exhausted retries", id);
            return;
        }
        int delaySeconds = Math.min(300, 1 << Math.min(attempts, 8));
        db.sql("UPDATE actor_handoff_outbox SET status='PENDING',next_attempt_at=now()+(:delay * interval '1 second'), "
                + "last_error=:err,updated_at=now() WHERE event_id=:id")
                .param("delay", delaySeconds).param("err", truncate(error)).param("id", id).update();
    }

    private static String rejectionReceiptOrBody(String body, UUID eventId) {
        try {
            JsonNode receipt = parseReceipt(body, eventId);
            return toJson(receipt);
        } catch (RuntimeException ignored) {
            return jsonOrEmpty(body);
        }
    }

    private static JsonNode parseReceipt(String body, UUID expectedEventId) {
        try {
            JsonNode envelope = JSON.readTree(body);
            JsonNode receipt = envelope == null ? null : envelope.get("receipt");
            if (receipt == null || !receipt.isObject()) throw new IllegalArgumentException("ACTOR response has no receipt object");
            UUID eventId = UUID.fromString(receipt.path("event_id").asText());
            if (!expectedEventId.equals(eventId)) throw new IllegalArgumentException("ACTOR receipt eventId does not match the handoff");
            if (receipt.path("receiver").asText().isBlank()) throw new IllegalArgumentException("ACTOR receipt has no receiver");
            String status = receipt.path("status").asText();
            if (!List.of("accepted", "duplicate", "rejected").contains(status)) {
                throw new IllegalArgumentException("ACTOR receipt has an unsupported status");
            }
            Instant.parse(receipt.path("received_at").asText());
            if ("rejected".equals(status) && receipt.path("reason").asText().isBlank()) {
                throw new IllegalArgumentException("Rejected ACTOR receipt has no reason");
            }
            return receipt;
        } catch (Exception ex) {
            if (ex instanceof IllegalArgumentException illegal) throw illegal;
            throw new IllegalArgumentException("ACTOR response contains an invalid receipt", ex);
        }
    }

    private static String toJson(JsonNode value) {
        try { return JSON.writeValueAsString(value); }
        catch (Exception ex) { throw new IllegalStateException("Could not serialize ACTOR receipt", ex); }
    }

    private static String jsonOrEmpty(String body) {
        if (body == null || body.isBlank()) return "{}";
        try { JSON.readTree(body); return body; }
        catch (Exception ignored) { return "{}"; }
    }
    private static String truncate(String value) { return value == null ? null : value.substring(0, Math.min(2000, value.length())); }
    private record Handoff(UUID specId, String markdown, int attempts) {}
}
