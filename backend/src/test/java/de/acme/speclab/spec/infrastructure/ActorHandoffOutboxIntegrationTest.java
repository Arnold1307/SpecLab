package de.acme.speclab.spec.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.spec.application.ActorHandoffProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = "speclab.handoff.poll-interval=PT1H")
@Import(TestcontainersConfig.class)
class ActorHandoffOutboxIntegrationTest {
    private static final UUID TEAM_ID = UUID.fromString("b1000000-0000-0000-0000-000000000001");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<CapturedRequest> REQUESTS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger RESPONSE_STATUS = new AtomicInteger(200);
    private static final AtomicReference<String> RESPONSE_BODY = new AtomicReference<>(
            "{\"taskId\":\"00000000-0000-0000-0000-000000000001\",\"receipt\":"
                    + "{\"event_id\":\"%EVENT_ID%\",\"receiver\":\"ACTOR\",\"status\":\"accepted\","
                    + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");
    private static HttpServer receiver;

    @Autowired ActorHandoffOutbox outbox;
    @Autowired JdbcClient db;
    @Autowired ActorHandoffProperties handoffProperties;
    @Autowired PlatformTransactionManager transactionManager;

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
        REQUESTS.clear();
        RESPONSE_STATUS.set(200);
        RESPONSE_BODY.set("{\"taskId\":\"00000000-0000-0000-0000-000000000001\",\"receipt\":"
                + "{\"event_id\":\"%EVENT_ID%\",\"receiver\":\"ACTOR\",\"status\":\"accepted\","
                + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");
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

        CapturedRequest request = REQUESTS.getFirst();
        assertThat(request).isNotNull();
        assertThat(request.path()).isEqualTo("/api/v1/teams/" + TEAM_ID + "/specs/import");
        assertThat(request.token()).isEqualTo("integration-test-token");
        assertThat(request.eventId()).isEqualTo(eventId.toString());
        JsonNode body = JSON.readTree(request.body());
        assertThat(body.path("markdown").asText()).isEqualTo(markdown);
        assertThat(status(eventId)).isEqualTo("ACCEPTED");
        assertThat(receipt(eventId).path("event_id").asText()).isEqualTo(eventId.toString());
        assertThat(receipt(eventId).path("status").asText()).isEqualTo("accepted");
        assertThat(attempts(eventId)).isEqualTo(1);
    }

    @Test
    void retriesTransientFailureWithOriginalEventId() throws Exception {
        UUID eventId = enqueue("Retry this delivery.");
        RESPONSE_STATUS.set(503);
        RESPONSE_BODY.set("{\"status\":\"temporarily_unavailable\"}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("PENDING");
        assertThat(attempts(eventId)).isEqualTo(1);
        assertThat(REQUESTS).hasSize(1);
        String firstEventId = REQUESTS.getFirst().eventId();
        db.sql("UPDATE actor_handoff_outbox SET next_attempt_at=now() WHERE event_id=:id").param("id", eventId).update();
        RESPONSE_STATUS.set(200);
        RESPONSE_BODY.set("{\"taskId\":\"00000000-0000-0000-0000-000000000001\",\"receipt\":"
                + "{\"event_id\":\"%EVENT_ID%\",\"receiver\":\"ACTOR\",\"status\":\"accepted\","
                + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("ACCEPTED");
        assertThat(attempts(eventId)).isEqualTo(2);
        assertThat(REQUESTS).hasSize(2);
        assertThat(REQUESTS.get(1).eventId()).isEqualTo(firstEventId);
        assertThat(firstEventId).isEqualTo(eventId.toString());
        assertThat(receipt(eventId).path("event_id").asText()).isEqualTo(eventId.toString());
    }

    @Test
    void retriesRateLimitThenDeadLettersAfterMaximumAttempts() {
        UUID eventId = enqueue("Respect rate limits and stop after the retry budget.");
        RESPONSE_STATUS.set(429);
        RESPONSE_BODY.set("{\"status\":\"rate_limited\"}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("PENDING");
        assertThat(attempts(eventId)).isEqualTo(1);
        assertThat(lastError(eventId)).contains("429");

        RESPONSE_STATUS.set(503);
        for (int retry = 0; retry < 4; retry++) {
            db.sql("UPDATE actor_handoff_outbox SET next_attempt_at=now() WHERE event_id=:id")
                    .param("id", eventId).update();
            outbox.relay();
        }

        assertThat(status(eventId)).isEqualTo("FAILED");
        assertThat(attempts(eventId)).isEqualTo(5);
        assertThat(REQUESTS).hasSize(5);
    }

    @Test
    void recordsPermanentActorRejectionAndItsReceipt() throws Exception {
        UUID eventId = enqueue("Reject this delivery.");
        RESPONSE_STATUS.set(422);
        RESPONSE_BODY.set("{\"code\":\"INVALID_SPEC\",\"receipt\":{\"event_id\":\"%EVENT_ID%\","
                + "\"receiver\":\"ACTOR\",\"status\":\"rejected\",\"reason\":\"invalid_spec\","
                + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("REJECTED");
        assertThat(attempts(eventId)).isEqualTo(1);
        assertThat(receipt(eventId).path("reason").asText()).isEqualTo("invalid_spec");
    }

    @Test
    void persistsDuplicateReceiptAsSuccessfulIdempotentDelivery() throws Exception {
        UUID eventId = enqueue("Already imported spec.");
        RESPONSE_BODY.set("{\"taskId\":\"00000000-0000-0000-0000-000000000001\",\"receipt\":"
                + "{\"event_id\":\"%EVENT_ID%\",\"receiver\":\"ACTOR\",\"status\":\"duplicate\","
                + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("ACCEPTED");
        assertThat(receipt(eventId).path("status").asText()).isEqualTo("duplicate");
    }

    @Test
    void twoRelayInstancesCannotClaimTheSamePendingEventAndStaleClaimsCanBeRecovered() {
        UUID eventId = enqueue("Claim this once at a time.");
        ActorHandoffOutbox secondInstance = new ActorHandoffOutbox(db, handoffProperties, transactionManager);

        assertThat(outbox.claimBatch()).containsExactly(eventId);
        assertThat(secondInstance.claimBatch()).doesNotContain(eventId);

        db.sql("UPDATE actor_handoff_outbox SET updated_at=now()-interval '3 minutes' WHERE event_id=:id")
                .param("id", eventId).update();

        assertThat(secondInstance.claimBatch()).containsExactly(eventId);
        assertThat(attempts(eventId)).isEqualTo(2);
    }

    @Test
    void retriesSuccessfulHttpResponseWithoutValidMatchingReceipt() throws Exception {
        UUID eventId = enqueue("Do not acknowledge without a correlated receipt.");
        RESPONSE_BODY.set("{\"taskId\":\"00000000-0000-0000-0000-000000000001\",\"receipt\":"
                + "{\"event_id\":\"00000000-0000-0000-0000-000000000099\",\"receiver\":\"ACTOR\","
                + "\"status\":\"accepted\",\"received_at\":\"2026-11-14T10:00:00Z\"}}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("PENDING");
        assertThat(attempts(eventId)).isEqualTo(1);
        assertThat(lastError(eventId)).contains("does not match");
    }

    @Test
    void recordsRejectedReceiptEvenWhenActorRespondsWithSuccessStatus() throws Exception {
        UUID eventId = enqueue("ACTOR can return an explicit rejection receipt.");
        RESPONSE_BODY.set("{\"receipt\":{\"event_id\":\"%EVENT_ID%\",\"receiver\":\"ACTOR\","
                + "\"status\":\"rejected\",\"reason\":\"invalid_spec\","
                + "\"received_at\":\"2026-11-14T10:00:00Z\"}}");

        outbox.relay();

        assertThat(status(eventId)).isEqualTo("REJECTED");
        assertThat(receipt(eventId).path("status").asText()).isEqualTo("rejected");
        assertThat(receipt(eventId).path("reason").asText()).isEqualTo("invalid_spec");
    }

    private UUID enqueue(String markdown) {
        UUID specVersionId = db.sql("SELECT sv.id FROM spec_version sv JOIN work_item wi ON wi.id=sv.work_item_id "
                        + "WHERE wi.key='PROJ-365' ORDER BY sv.version_no LIMIT 1")
                .query(UUID.class).single();
        return outbox.enqueue(specVersionId, "tom", "sha256:abc123", markdown);
    }

    private static void accept(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        REQUESTS.add(new CapturedRequest(exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("X-Actor-Handoff-Token"),
                exchange.getRequestHeaders().getFirst("X-SDLC-Event-Id"), body));
        String responseBody = RESPONSE_BODY.get().replace("%EVENT_ID%", exchange.getRequestHeaders().getFirst("X-SDLC-Event-Id"));
        byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(RESPONSE_STATUS.get(), response.length);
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

    private String lastError(UUID eventId) {
        return db.sql("SELECT last_error FROM actor_handoff_outbox WHERE event_id=:id")
                .param("id", eventId).query(String.class).single();
    }

    private record CapturedRequest(String path, String token, String eventId, String body) {}
}
