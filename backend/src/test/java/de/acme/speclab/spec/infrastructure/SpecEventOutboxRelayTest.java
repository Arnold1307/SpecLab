package de.acme.speclab.spec.infrastructure;

import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.TestcontainersConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WS-25 A-1 (AK-1, Relay-Teil): Der Einreihvorgang bleibt erhalten, wenn der Empfänger antwortet, Fehler
 * werden mit derselben event_id wiederholt, und ein 4xx stoppt die Zustellung ohne Wiederholung.
 * Die Teststellung ersetzt „company-mcp nicht erreichbar“ durch 503 vom lokalen HTTP-Server.
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
        "speclab.ai.api-key-present=test-key",
        // Der geplante Lauf soll im Test nicht parallel laufen; der Test ruft relay() selbst auf.
        "speclab.events.poll-interval=PT1H"})
class SpecEventOutboxRelayTest {

    private static final String TENANT = "a1a1a1a1-0000-4000-8000-000000000001";
    private static final String TOKEN = "mcp-secret";
    private static final HttpServer SERVER;
    private static final List<Received> RECEIVED = new CopyOnWriteArrayList<>();
    private static final AtomicInteger STATUS = new AtomicInteger(200);

    static {
        try {
            SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            SERVER.createContext("/api/v1/events", exchange -> {
                RECEIVED.add(new Received(
                        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                        exchange.getRequestHeaders().getFirst("X-SDLC-Event-Id"),
                        exchange.getRequestHeaders().getFirst("X-Company-Mcp-Token"),
                        exchange.getRequestHeaders().getFirst("X-SDLC-Tenant-Id")));
                exchange.sendResponseHeaders(STATUS.get(), -1);
                exchange.close();
            });
            SERVER.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void eventSettings(DynamicPropertyRegistry registry) {
        registry.add("speclab.events.url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
        registry.add("speclab.events.token", () -> TOKEN);
        registry.add("speclab.events.tenant-id", () -> TENANT);
    }

    @Autowired
    private SpecEventOutbox outbox;

    @Autowired
    private JdbcClient db;

    @BeforeEach
    void reset() {
        RECEIVED.clear();
        STATUS.set(200);
        db.sql("DELETE FROM spec_event_outbox").update();
    }

    @Test
    void retriesWithTheSameEventIdUntilAccepted() {
        UUID eventId = enqueue();

        STATUS.set(503);
        outbox.relay();
        assertThat(status(eventId)).isEqualTo("PENDING");

        // Backoff überspringen, damit der nächste Lauf den Eintrag sofort aufnimmt.
        STATUS.set(201);
        db.sql("UPDATE spec_event_outbox SET next_attempt_at=now() WHERE event_id=:id").param("id", eventId).update();
        outbox.relay();

        assertThat(status(eventId)).isEqualTo("DELIVERED");
        assertThat(RECEIVED).hasSize(2);
        assertThat(RECEIVED).allSatisfy(r -> {
            assertThat(r.eventId()).isEqualTo(eventId.toString());
            assertThat(r.token()).isEqualTo(TOKEN);
            assertThat(r.tenant()).isEqualTo(TENANT);
            // jsonb normalisiert die Leerzeichen; geprüft wird der Wert, nicht die Schreibweise.
            assertThat(r.body()).contains(eventId.toString());
        });
    }

    @Test
    void clientErrorIsRejectedWithoutRetry() {
        UUID eventId = enqueue();

        STATUS.set(422);
        outbox.relay();

        assertThat(status(eventId)).isEqualTo("REJECTED");
        assertThat(RECEIVED).hasSize(1);
    }

    @Test
    void deliveredEventIsNotSentAgain() {
        UUID eventId = enqueue();

        outbox.relay();
        outbox.relay();

        assertThat(status(eventId)).isEqualTo("DELIVERED");
        assertThat(RECEIVED).hasSize(1);
    }

    private UUID enqueue() {
        UUID eventId = UUID.randomUUID();
        outbox.enqueue(eventId, UUID.randomUUID(), "spec.approved",
                Map.of("event_id", eventId.toString(), "event_type", "spec.approved"));
        return eventId;
    }

    private String status(UUID eventId) {
        return db.sql("SELECT status FROM spec_event_outbox WHERE event_id=:id")
                .param("id", eventId)
                .query(String.class)
                .single();
    }

    private record Received(String body, String eventId, String token, String tenant) {}
}
