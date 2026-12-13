package de.acme.speclab.spec.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * WS-25 A-1: Outbox für sdlc-event/v1 an company-mcp. {@link #enqueue} läuft in der Transaktion der
 * Freigabe; {@link #relay} sendet nach dem Commit. Die event_id steht schon beim Einreihen fest und
 * wird bei jedem Versuch unverändert mitgeschickt, damit der Empfänger Wiederholungen erkennt.
 * Ohne Konfiguration bleiben Einträge PENDING (sichtbar, nicht verloren).
 */
@Component
public class SpecEventOutbox {
    private static final Logger LOG = LoggerFactory.getLogger(SpecEventOutbox.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final int BATCH_SIZE = 10;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcClient db;
    private final TransactionTemplate transactions;
    private final RestClient client = RestClient.create();
    private final String eventsUrl;
    private final String serviceToken;
    private final String tenantId;

    public SpecEventOutbox(JdbcClient db,
                           PlatformTransactionManager transactionManager,
                           @Value("${speclab.events.url:}") String eventsUrl,
                           @Value("${speclab.events.token:}") String serviceToken,
                           @Value("${speclab.events.tenant-id:}") String tenantId) {
        this.db = db;
        this.transactions = new TransactionTemplate(transactionManager);
        this.eventsUrl = eventsUrl == null ? "" : eventsUrl.strip();
        this.serviceToken = serviceToken == null ? "" : serviceToken.strip();
        this.tenantId = tenantId == null ? "" : tenantId.strip();
    }

    /** Reiht ein Ereignis ein. Teilt sich die Transaktion des Aufrufers. */
    @Transactional
    public void enqueue(UUID eventId, UUID specVersionId, String eventType, Map<String, Object> envelope) {
        db.sql("INSERT INTO spec_event_outbox(event_id,event_type,spec_version_id,body,status,next_attempt_at) "
                        + "VALUES(:id,:type,:spec,CAST(:body AS jsonb),'PENDING',now())")
                .param("id", eventId)
                .param("type", eventType)
                .param("spec", specVersionId)
                .param("body", toJson(envelope))
                .update();
    }

    @Scheduled(fixedDelayString = "${speclab.events.poll-interval:PT5S}")
    public void relay() {
        if (!configured()) {
            return;
        }
        for (UUID id : claimBatch()) {
            deliver(id);
        }
    }

    /** true, wenn Ziel-URL, Dienst-Token und Mandant gesetzt sind. */
    public boolean configured() {
        return !eventsUrl.isEmpty() && !serviceToken.isEmpty() && !tenantId.isEmpty();
    }

    /** Fehlende Einstellungen für Health-Anzeige und Log (ohne Werte). */
    public String missingSettings() {
        StringBuilder missing = new StringBuilder();
        if (eventsUrl.isEmpty()) missing.append("COMPANY_MCP_EVENTS_URL ");
        if (serviceToken.isEmpty()) missing.append("COMPANY_MCP_SERVICE_TOKEN ");
        if (tenantId.isEmpty()) missing.append("COMPANY_MCP_TENANT_ID ");
        return missing.toString().strip();
    }

    /** Anzahl der Einträge je Status (für die Health-Anzeige). */
    public Map<String, Long> countByStatus() {
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        db.sql("SELECT status, count(*) FROM spec_event_outbox GROUP BY status ORDER BY status")
                .query((rs, n) -> Map.entry(rs.getString(1), rs.getLong(2)))
                .list()
                .forEach(e -> counts.put(e.getKey(), e.getValue()));
        return counts;
    }

    List<UUID> claimBatch() {
        return transactions.execute(status -> db.sql(
                        "WITH picked AS (SELECT event_id FROM spec_event_outbox WHERE "
                                + "(status='PENDING' AND next_attempt_at<=now()) "
                                + "OR (status='SENDING' AND updated_at<now()-interval '2 minutes') "
                                + "ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT " + BATCH_SIZE + ") "
                                + "UPDATE spec_event_outbox o SET status='SENDING', attempts=attempts+1, updated_at=now() "
                                + "FROM picked WHERE o.event_id=picked.event_id RETURNING o.event_id")
                .query(UUID.class).list());
    }

    private void deliver(UUID id) {
        Row row = db.sql("SELECT body::text, attempts FROM spec_event_outbox WHERE event_id=:id")
                .param("id", id)
                .query((rs, n) -> new Row(rs.getString(1), rs.getInt(2)))
                .single();
        try {
            int code = client.post()
                    .uri(SpecApprovedEventPublisher.normalizeEndpoint(eventsUrl))
                    .header("Content-Type", "application/json")
                    .header("X-Company-Mcp-Token", serviceToken)
                    .header("X-SDLC-Tenant-Id", tenantId)
                    .header("X-SDLC-Event-Id", id.toString())
                    .body(row.body())
                    .retrieve()
                    .toBodilessEntity()
                    .getStatusCode()
                    .value();
            if (code == 200 || code == 201) {
                db.sql("UPDATE spec_event_outbox SET status='DELIVERED', last_error=NULL, updated_at=now() WHERE event_id=:id")
                        .param("id", id).update();
            } else {
                retry(id, row.attempts(), "HTTP " + code);
            }
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            if (ex.getStatusCode().is4xxClientError() && code != 429) {
                db.sql("UPDATE spec_event_outbox SET status='REJECTED', last_error=:err, updated_at=now() WHERE event_id=:id")
                        .param("err", truncate("HTTP " + code)).param("id", id).update();
                LOG.error("spec.approved {} rejected by company-mcp with HTTP {}", id, code);
            } else {
                retry(id, row.attempts(), "HTTP " + code);
            }
        } catch (RuntimeException ex) {
            retry(id, row.attempts(), ex.getClass().getSimpleName());
        }
    }

    private void retry(UUID id, int attempts, String error) {
        if (attempts >= MAX_ATTEMPTS) {
            db.sql("UPDATE spec_event_outbox SET status='FAILED', last_error=:err, updated_at=now() WHERE event_id=:id")
                    .param("err", truncate(error)).param("id", id).update();
            LOG.error("spec.approved {} exhausted retries", id);
            return;
        }
        int delaySeconds = Math.min(300, 1 << Math.min(attempts, 8));
        db.sql("UPDATE spec_event_outbox SET status='PENDING', next_attempt_at=now()+(:delay * interval '1 second'), "
                        + "last_error=:err, updated_at=now() WHERE event_id=:id")
                .param("delay", delaySeconds).param("err", truncate(error)).param("id", id).update();
    }

    private static String toJson(Map<String, Object> envelope) {
        try {
            return JSON.writeValueAsString(envelope);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize sdlc-event envelope", ex);
        }
    }

    private static String truncate(String value) {
        return value == null ? null : value.substring(0, Math.min(2000, value.length()));
    }

    private record Row(String body, int attempts) {}
}
