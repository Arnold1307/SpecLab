package de.acme.speclab.webhook.application;

import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.events.WorkItemCreated;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

// Eigener Kontext mit Geheimnisschlüssel und lokalen Zielen (nur Tests). Prüft den ganzen Weg:
// Ereignis → Zustellung → signierter HTTP-Aufruf → Statusauswertung in der Datenbank.
@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
        "speclab.secret-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "speclab.webhooks.allow-http=true",
        "speclab.webhooks.allow-private-targets=true"
})
class WebhookRelayIntegrationTest {

    private static HttpServer receiver;
    private static final List<Map<String, String>> received = new CopyOnWriteArrayList<>();

    @Autowired ApplicationEventPublisher events;
    @Autowired WebhookSubscriptions subscriptions;
    @Autowired WebhookRelay relay;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> created = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void startReceiver() throws IOException {
        receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        receiver.createContext("/ok", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            received.add(Map.of(
                    "body", body,
                    "event", ex.getRequestHeaders().getFirst("X-Speclab-Event"),
                    "signature", ex.getRequestHeaders().getFirst("X-Speclab-Signature")));
            reply(ex, 204);
        });
        receiver.createContext("/fail", ex -> {
            ex.getRequestBody().readAllBytes();
            reply(ex, 500);
        });
        receiver.start();
    }

    @AfterAll
    static void stopReceiver() {
        receiver.stop(0);
    }

    @AfterEach
    void cleanup() {
        for (UUID id : created) {
            jdbc.update("DELETE FROM webhook_subscription WHERE id = ?", id);
        }
        created.clear();
        received.clear();
    }

    private static void reply(com.sun.net.httpserver.HttpExchange ex, int code) throws IOException {
        ex.sendResponseHeaders(code, -1);
        try (OutputStream ignored = ex.getResponseBody()) {
            // Leere Antwort.
        }
    }

    private String target(String path) {
        return "http://127.0.0.1:" + receiver.getAddress().getPort() + path;
    }

    private Map<String, Object> deliveryFor(UUID subscription) {
        return jdbc.queryForMap("SELECT status, attempts, last_status, next_attempt_at > now() AS later "
                + "FROM webhook_delivery WHERE subscription_id = ?", subscription);
    }

    @Test void signedDeliveryReachesReceiverAndIsMarkedDelivered() {
        WebhookSubscriptions.Created sub = subscriptions.create("relay-ok", target("/ok"),
                List.of("work-item.created"), "tester");
        created.add(sub.subscription().id());

        events.publishEvent(new WorkItemCreated(UUID.randomUUID(), "SPEC-RELAY", "feature", "tester"));
        relay.relay();

        assertThat(deliveryFor(sub.subscription().id()))
                .containsEntry("status", "DELIVERED")
                .containsEntry("attempts", 1)
                .containsEntry("last_status", 204);
        assertThat(received).hasSize(1);
        Map<String, String> call = received.get(0);
        assertThat(call.get("event")).isEqualTo("work-item.created");
        assertThat(call.get("body")).contains("SPEC-RELAY", "work-item.created", "occurredAt");
        // Empfängerseite: Signatur mit dem ausgegebenen Geheimnis nachrechnen.
        String signed = call.get("signature");
        long t = Long.parseLong(signed.substring(2, signed.indexOf(',')));
        assertThat(signed).isEqualTo(WebhookSigner.header(sub.secret(), t, call.get("body")));
    }

    @Test void serverErrorKeepsDeliveryPendingForRetryWithBackoff() {
        WebhookSubscriptions.Created sub = subscriptions.create("relay-fail", target("/fail"),
                List.of("work-item.created"), "tester");
        created.add(sub.subscription().id());

        events.publishEvent(new WorkItemCreated(UUID.randomUUID(), "SPEC-RETRY", "feature", "tester"));
        relay.relay();

        assertThat(deliveryFor(sub.subscription().id()))
                .containsEntry("status", "PENDING")
                .containsEntry("attempts", 1)
                .containsEntry("last_status", 500)
                .containsEntry("later", true);
    }
}
