package de.acme.speclab.webhook.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.SecretCipher;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sendet fällige Zustellungen. Mehrere Instanzen teilen sich die Arbeit über {@code FOR UPDATE SKIP LOCKED}.
 * Hängen gebliebene Einträge (SENDING, älter als zwei Minuten) werden erneut aufgenommen.
 */
@Component
class WebhookRelay {

    private static final Logger LOG = LoggerFactory.getLogger(WebhookRelay.class);
    private static final int BATCH_SIZE = 10;

    private final JdbcClient db;
    private final TransactionTemplate transactions;
    private final SecretCipher cipher;
    private final WebhookUrlPolicy urlPolicy;
    private final WebhookSender sender;
    private final Clock clock;

    WebhookRelay(JdbcClient db, PlatformTransactionManager transactionManager, SecretCipher cipher,
                 WebhookUrlPolicy urlPolicy, WebhookSender sender) {
        this.db = db;
        this.transactions = new TransactionTemplate(transactionManager);
        this.cipher = cipher;
        this.urlPolicy = urlPolicy;
        this.sender = sender;
        this.clock = Clock.systemUTC();
    }

    @Scheduled(fixedDelayString = "${speclab.webhooks.poll-interval:PT5S}")
    public void relay() {
        for (UUID id : claimBatch()) {
            deliver(id);
        }
    }

    List<UUID> claimBatch() {
        return transactions.execute(status -> db.sql(
                        "WITH picked AS (SELECT id FROM webhook_delivery WHERE "
                                + "(status='PENDING' AND next_attempt_at<=now()) "
                                + "OR (status='SENDING' AND updated_at<now()-interval '2 minutes') "
                                + "ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT " + BATCH_SIZE + ") "
                                + "UPDATE webhook_delivery d SET status='SENDING', attempts=attempts+1, updated_at=now() "
                                + "FROM picked WHERE d.id=picked.id RETURNING d.id")
                .query(UUID.class).list());
    }

    void deliver(UUID id) {
        Row row = db.sql("SELECT d.body::text, d.event_type, d.attempts, s.url, s.secret_enc, s.enabled "
                        + "FROM webhook_delivery d JOIN webhook_subscription s ON s.id=d.subscription_id WHERE d.id=:id")
                .param("id", id)
                .query((rs, n) -> new Row(rs.getString(1), rs.getString(2), rs.getInt(3),
                        rs.getString(4), rs.getString(5), rs.getBoolean(6)))
                .optional()
                .orElse(null);
        if (row == null) {
            return; // Abo wurde inzwischen gelöscht; die Zustellung ist mit gelöscht.
        }
        if (!row.enabled()) {
            finish(id, "REJECTED", null, "Abo deaktiviert");
            return;
        }
        try {
            URI uri = urlPolicy.validate(row.url());
            String secret = cipher.decrypt(row.secretEnc());
            String signature = WebhookSigner.header(secret, Instant.now(clock).getEpochSecond(), row.body());
            WebhookSender.Result result = sender.send(uri, id, row.eventType(), row.body(), signature);
            apply(id, result, row.attempts());
        } catch (WebhookUrlPolicy.UnresolvableTargetException e) {
            // DNS vorübergehend nicht erreichbar: später erneut versuchen.
            retry(id, row.attempts(), null, e.getMessage());
        } catch (DomainRuleViolation e) {
            // Die Ziel-URL ist nicht mehr zulässig (z. B. DNS zeigt jetzt intern). Wiederholen hilft nicht.
            finish(id, "FAILED", null, e.getMessage());
        } catch (RuntimeException e) {
            LOG.warn("Webhook-Zustellung {} schlug fehl: {}", id, e.getClass().getSimpleName());
            retry(id, row.attempts(), null, e.getClass().getSimpleName());
        }
    }

    private void apply(UUID id, WebhookSender.Result result, int attempts) {
        switch (WebhookRetryPolicy.decide(result, attempts)) {
            case DELIVERED -> finish(id, "DELIVERED", result.status(), null);
            case REJECTED -> finish(id, "REJECTED", result.status(), "HTTP " + result.status());
            case FAILED -> finish(id, "FAILED", result.status(), describe(result));
            case RETRY -> retry(id, attempts, result.status(), describe(result));
        }
    }

    private void retry(UUID id, int attempts, Integer status, String error) {
        if (WebhookRetryPolicy.decide(new WebhookSender.Result(status, error), attempts)
                == WebhookRetryPolicy.Decision.FAILED) {
            finish(id, "FAILED", status, error);
            return;
        }
        db.sql("UPDATE webhook_delivery SET status='PENDING', last_status=:status, last_error=:err, "
                        + "next_attempt_at=now()+CAST(:delay AS interval), updated_at=now() WHERE id=:id")
                .param("status", status)
                .param("err", truncate(error))
                .param("delay", WebhookRetryPolicy.backoff(attempts).toSeconds() + " seconds")
                .param("id", id)
                .update();
    }

    private void finish(UUID id, String status, Integer lastStatus, String error) {
        db.sql("UPDATE webhook_delivery SET status=:status, last_status=:code, last_error=:err, updated_at=now() "
                        + "WHERE id=:id")
                .param("status", status)
                .param("code", lastStatus)
                .param("err", truncate(error))
                .param("id", id)
                .update();
    }

    private static String describe(WebhookSender.Result result) {
        return result.status() != null ? "HTTP " + result.status() : result.error();
    }

    private static String truncate(String value) {
        if (value == null) return null;
        return value.length() > 500 ? value.substring(0, 500) : value;
    }

    private record Row(String body, String eventType, int attempts, String url, String secretEnc, boolean enabled) {}
}
