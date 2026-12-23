package de.acme.speclab.webhook.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.SecretCipher;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Verwaltung der Webhook-Abos und Einsicht in die Zustellungen. Nur für Administratorinnen erreichbar (API). */
@Service
public class WebhookSubscriptions {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_NAME = 100;
    private static final int MAX_DELIVERY_LIST = 50;

    /** Anlage-Ergebnis. Das Geheimnis wird nur hier einmal im Klartext ausgegeben. */
    public record Created(SubscriptionView subscription, String secret) {}

    public record SubscriptionView(UUID id, String name, String url, List<String> eventTypes,
                                   boolean enabled, String createdBy, Instant createdAt) {}

    public record DeliveryView(UUID id, String eventType, String status, int attempts, Integer lastStatus,
                               String lastError, Instant createdAt, Instant updatedAt) {}

    private final JdbcClient db;
    private final SecretCipher cipher;
    private final WebhookUrlPolicy urlPolicy;
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    WebhookSubscriptions(JdbcClient db, SecretCipher cipher, WebhookUrlPolicy urlPolicy) {
        this.db = db;
        this.cipher = cipher;
        this.urlPolicy = urlPolicy;
    }

    public Created create(String name, String url, List<String> eventTypes, String createdBy) {
        String cleanName = name == null ? "" : name.strip();
        if (cleanName.isEmpty() || cleanName.length() > MAX_NAME) {
            throw new DomainRuleViolation("Name fehlt oder ist länger als " + MAX_NAME + " Zeichen.");
        }
        URI uri = urlPolicy.validate(url);
        List<String> types = normalizeTypes(eventTypes);
        if (!cipher.isAvailable()) {
            throw new DomainRuleViolation("Webhooks brauchen einen Geheimnisschlüssel (SPECLAB_SECRET_KEY). "
                    + "Ohne ihn können keine Signaturen gespeichert werden.");
        }
        UUID id = UUID.randomUUID();
        String secret = newSecret();
        db.sql("INSERT INTO webhook_subscription(id,name,url,secret_enc,event_types,enabled,created_by,created_at) "
                        + "VALUES(:id,:name,:url,:secret,CAST(:types AS jsonb),true,:by,now())")
                .param("id", id)
                .param("name", cleanName)
                .param("url", uri.toString())
                .param("secret", cipher.encrypt(secret))
                .param("types", toJson(types))
                .param("by", createdBy)
                .update();
        return new Created(find(id), secret);
    }

    public List<SubscriptionView> list() {
        return db.sql(SELECT_SUBSCRIPTION + " ORDER BY created_at")
                .query((rs, n) -> toView(rs)).list();
    }

    public SubscriptionView setEnabled(UUID id, boolean enabled) {
        int changed = db.sql("UPDATE webhook_subscription SET enabled=:enabled WHERE id=:id")
                .param("enabled", enabled).param("id", id).update();
        if (changed == 0) throw new NotFoundException("Webhook nicht gefunden.");
        return find(id);
    }

    public void delete(UUID id) {
        int changed = db.sql("DELETE FROM webhook_subscription WHERE id=:id").param("id", id).update();
        if (changed == 0) throw new NotFoundException("Webhook nicht gefunden.");
    }

    public List<DeliveryView> deliveries(UUID subscriptionId) {
        find(subscriptionId);
        return db.sql("SELECT id,event_type,status,attempts,last_status,last_error,created_at,updated_at "
                        + "FROM webhook_delivery WHERE subscription_id=:id ORDER BY created_at DESC LIMIT " + MAX_DELIVERY_LIST)
                .param("id", subscriptionId)
                .query((rs, n) -> new DeliveryView(
                        rs.getObject("id", UUID.class), rs.getString("event_type"), rs.getString("status"),
                        rs.getInt("attempts"), (Integer) rs.getObject("last_status"), rs.getString("last_error"),
                        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant()))
                .list();
    }

    SubscriptionView find(UUID id) {
        return db.sql(SELECT_SUBSCRIPTION + " WHERE id=:id").param("id", id)
                .query((rs, n) -> toView(rs)).optional()
                .orElseThrow(() -> new NotFoundException("Webhook nicht gefunden."));
    }

    private static final String SELECT_SUBSCRIPTION =
            "SELECT id,name,url,event_types::text,enabled,created_by,created_at FROM webhook_subscription";

    private SubscriptionView toView(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SubscriptionView(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("url"),
                parseTypes(rs.getString("event_types")), rs.getBoolean("enabled"),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant());
    }

    private static List<String> normalizeTypes(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            throw new DomainRuleViolation("Mindestens ein Ereignistyp ist nötig.");
        }
        for (String type : requested) {
            if (!WebhookEventType.ALL.contains(type)) {
                throw new DomainRuleViolation("Unbekannter Ereignistyp: " + type);
            }
        }
        return requested.stream().distinct().toList();
    }

    private List<String> parseTypes(String stored) {
        try {
            return JSON.readValue(stored, JSON.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Gespeicherte Ereignistypen sind ungültig", e);
        }
    }

    private String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("JSON-Ausgabe fehlgeschlagen", e);
        }
    }

    private static String newSecret() {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        return "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }
}
