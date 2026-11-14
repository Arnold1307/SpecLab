package de.acme.speclab.spec.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.TestcontainersConfig;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = "speclab.handoff.poll-interval=PT1H")
@Import(TestcontainersConfig.class)
class ActorHandoffOutboxIntegrationTest {
    private static final UUID TEAM_ID = UUID.fromString("b1000000-0000-0000-0000-000000000001");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicReference<CapturedRequest> REQUEST = new AtomicReference<>();
    private static HttpServer receiver;

    @Autowired ActorHandoffOutbox outbox;
    @Autowired JdbcClient db;

    @DynamicPropertySource
    static void handoffProperties(DynamicPropertyRegistry properties) {
        try {
            receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            receiver.createContext("/api/v1/teams/" + TEAM_ID + "/specs/import", ActorHandoffOutboxIntegrationTest::accept);
            receiver.start();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not start local ACTOR test receiver", ex);
        }
        properties.add("speclab.handoff.actor-url", () -> "http://127.0.0.1:" + receiver.getAddress().getPort());
        properties.add("speclab.handoff.team-id", TEAM_ID::toString);
        properties.add("speclab.handoff.token", () -> "integration-test-token");
    }

    @AfterAll
    static void stopReceiver() {
        if (receiver != null) receiver.stop(0);
    }

    @BeforeEach
    void clearOutboxAndCapturedRequest() {
        db.sql("DELETE FROM actor_handoff_outbox").update();
        REQUEST.set(null);
    }

    @Test
    void persistsAndRelaysExportToActorAndStoresItsReceipt() throws Exception {
        UUID specVersionId = db.sql("SELECT sv.id FROM spec_version sv JOIN work_item wi ON wi.id=sv.work_item_id "
                        + "WHERE wi.key='PROJ-365' ORDER BY sv.version_no LIMIT 1")
                .query(UUID.class).single();
        String markdown = "# Factory spec\n\nA durable handoff.\n";

        UUID eventId = outbox.enqueue(specVersionId, "tom", "sha256:abc123", markdown);
        assertThat(status(eventId)).isEqualTo("PENDING");

        outbox.relay();

        CapturedRequest request = REQUEST.get();
        assertThat(request).isNotNull();
        assertThat(request.path()).isEqualTo("/api/v1/teams/" + TEAM_ID + "/specs/import");
        assertThat(request.token()).isEqualTo("integration-test-token");
        assertThat(request.eventId()).isEqualTo(eventId.toString());
        JsonNode body = JSON.readTree(request.body());
        assertThat(body.path("markdown").asText()).isEqualTo(markdown);
        assertThat(status(eventId)).isEqualTo("ACCEPTED");
        assertThat(receipt(eventId).path("receipt").asText()).isEqualTo("actor-receipt-42");
        assertThat(attempts(eventId)).isEqualTo(1);
    }

    private static void accept(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        REQUEST.set(new CapturedRequest(exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("X-Actor-Handoff-Token"),
                exchange.getRequestHeaders().getFirst("X-SDLC-Event-Id"), body));
        byte[] response = "{\"receipt\":\"actor-receipt-42\",\"status\":\"accepted\"}"
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        try (var stream = exchange.getResponseBody()) {
            stream.write(response);
        }
    }

    private String status(UUID eventId) {
        return db.sql("SELECT status FROM actor_handoff_outbox WHERE event_id=:id")
                .param("id", eventId).query(String.class).single();
    }

    private JsonNode receipt(UUID eventId) throws Exception {
        String raw = db.sql("SELECT receiver_receipt::text FROM actor_handoff_outbox WHERE event_id=:id")
                .param("id", eventId).query(String.class).single();
        return JSON.readTree(raw);
    }

    private int attempts(UUID eventId) {
        return db.sql("SELECT attempts FROM actor_handoff_outbox WHERE event_id=:id")
                .param("id", eventId).query(Integer.class).single();
    }

    private record CapturedRequest(String path, String token, String eventId, String body) {}
}
