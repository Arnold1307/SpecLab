package de.acme.speclab.spec.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.domain.SpecVersion;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SpecApprovedEventPublisherTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-11-25T20:00:00Z"), ZoneOffset.UTC);

    @Test
    void deliversValidSdlcEventEnvelopeWithHeaders() throws Exception {
        AtomicReference<String> receivedBody = new AtomicReference<>();
        AtomicReference<String> receivedToken = new AtomicReference<>();
        AtomicReference<String> receivedTenant = new AtomicReference<>();
        AtomicReference<String> receivedPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/events", exchange -> {
            receivedPath.set(exchange.getRequestURI().getPath());
            receivedToken.set(exchange.getRequestHeaders().getFirst("X-Company-Mcp-Token"));
            receivedTenant.set(exchange.getRequestHeaders().getFirst("X-SDLC-Tenant-Id"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            UUID workItemId = UUID.randomUUID();
            SpecVersion version = new SpecVersion(workItemId, 3);
            version.setTexts("Warum", "Was", "Design");
            SpecVersionRepository repo = mock(SpecVersionRepository.class);
            when(repo.findById(version.getId())).thenReturn(Optional.of(version));
            WorkItems workItems = mock(WorkItems.class);
            WorkItemView item = mock(WorkItemView.class);
            when(item.key()).thenReturn("SPEC-42");
            when(workItems.getById(workItemId)).thenReturn(item);

            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                    repo, workItems, emptyTracer(), HttpClient.newHttpClient(), FIXED_CLOCK,
                    baseUrl, "mcp-secret", "a1a1a1a1-0000-4000-8000-000000000001", "speclab-test");

            String result = publisher.onSpecApproved(new SpecApproved(workItemId, version.getId(), "persona-b"));

            assertThat(result).isEqualTo("sent");
            assertThat(receivedPath.get()).isEqualTo("/api/v1/events");
            assertThat(receivedToken.get()).isEqualTo("mcp-secret");
            assertThat(receivedTenant.get()).isEqualTo("a1a1a1a1-0000-4000-8000-000000000001");

            JsonNode env = JSON.readTree(receivedBody.get());
            assertThat(env.get("event_type").asText()).isEqualTo("spec.approved");
            assertThat(env.get("occurred_at").asText()).isEqualTo("2026-11-25T20:00:00Z");
            assertThat(env.get("trace_id").asText()).matches("^[0-9a-f]{32}$");
            assertThat(env.get("source").get("system").asText()).isEqualTo("speclab");
            assertThat(env.get("source").get("instance").asText()).isEqualTo("speclab-test");
            assertThat(env.get("spec_ref").get("ref").asText()).isEqualTo("SPEC-42");
            assertThat(env.get("spec_ref").get("version").asInt()).isEqualTo(3);
            assertThat(env.get("spec_ref").get("checksum").asText()).matches("^sha256:[0-9a-f]{64}$");
            assertThat(env.get("payload").get("spec_version_id").asText()).isEqualTo(version.getId().toString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void skipsWithoutNetworkCallWhenUnconfigured() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/events", exchange -> {
            hits.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                    mock(SpecVersionRepository.class), mock(WorkItems.class), emptyTracer(),
                    HttpClient.newHttpClient(), FIXED_CLOCK,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "", "tenant-id", "speclab-test");

            String result = publisher.onSpecApproved(new SpecApproved(UUID.randomUUID(), UUID.randomUUID(), "persona-b"));

            assertThat(result).isEqualTo("skipped");
            assertThat(hits.get()).isZero();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void returnsFailedOnHttpError() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/events", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            UUID workItemId = UUID.randomUUID();
            SpecVersion version = new SpecVersion(workItemId, 1);
            SpecVersionRepository repo = mock(SpecVersionRepository.class);
            when(repo.findById(version.getId())).thenReturn(Optional.of(version));
            WorkItems workItems = mock(WorkItems.class);
            WorkItemView item = mock(WorkItemView.class);
            when(item.key()).thenReturn("SPEC-1");
            when(workItems.getById(workItemId)).thenReturn(item);

            SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                    repo, workItems, emptyTracer(), HttpClient.newHttpClient(), FIXED_CLOCK,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "secret", "tenant-id", "speclab-test");

            assertThat(publisher.onSpecApproved(new SpecApproved(workItemId, version.getId(), "persona-b"))).isEqualTo("failed");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void normalizesEndpoint() {
        assertThat(SpecApprovedEventPublisher.normalizeEndpoint("http://mcp:8080"))
                .isEqualTo("http://mcp:8080/api/v1/events");
        assertThat(SpecApprovedEventPublisher.normalizeEndpoint("http://mcp:8080/"))
                .isEqualTo("http://mcp:8080/api/v1/events");
        assertThat(SpecApprovedEventPublisher.normalizeEndpoint("http://mcp:8080/api/v1/events/"))
                .isEqualTo("http://mcp:8080/api/v1/events");
    }

    @Test
    void approvedByIsTheApproverNotTheAuthor() throws Exception {
        AtomicReference<String> receivedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/events", exchange -> {
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            UUID workItemId = UUID.randomUUID();
            SpecVersion version = new SpecVersion(workItemId, 2);
            version.recordAuthorIfAbsent("persona-a");
            SpecVersionRepository repo = mock(SpecVersionRepository.class);
            when(repo.findById(version.getId())).thenReturn(Optional.of(version));
            WorkItems workItems = mock(WorkItems.class);
            WorkItemView item = mock(WorkItemView.class);
            when(item.key()).thenReturn("SPEC-7");
            when(workItems.getById(workItemId)).thenReturn(item);

            SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                    repo, workItems, emptyTracer(), HttpClient.newHttpClient(), FIXED_CLOCK,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "mcp-secret",
                    "a1a1a1a1-0000-4000-8000-000000000001", "speclab-test");

            String result = publisher.onSpecApproved(new SpecApproved(workItemId, version.getId(), "persona-b"));

            assertThat(result).isEqualTo("sent");
            JsonNode payload = JSON.readTree(receivedBody.get()).get("payload");
            assertThat(payload.get("approved_by").asText()).isEqualTo("persona-b");
            assertThat(payload.has("self_approved")).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void selfApprovalIsMarked() throws Exception {
        AtomicReference<String> receivedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/events", exchange -> {
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            UUID workItemId = UUID.randomUUID();
            SpecVersion version = new SpecVersion(workItemId, 2);
            version.recordAuthorIfAbsent("persona-a");
            SpecVersionRepository repo = mock(SpecVersionRepository.class);
            when(repo.findById(version.getId())).thenReturn(Optional.of(version));
            WorkItems workItems = mock(WorkItems.class);
            WorkItemView item = mock(WorkItemView.class);
            when(item.key()).thenReturn("SPEC-7");
            when(workItems.getById(workItemId)).thenReturn(item);

            SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                    repo, workItems, emptyTracer(), HttpClient.newHttpClient(), FIXED_CLOCK,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "mcp-secret",
                    "a1a1a1a1-0000-4000-8000-000000000001", "speclab-test");

            publisher.onSpecApproved(new SpecApproved(workItemId, version.getId(), "persona-a"));

            JsonNode payload = JSON.readTree(receivedBody.get()).get("payload");
            assertThat(payload.get("approved_by").asText()).isEqualTo("persona-a");
            assertThat(payload.get("self_approved").asBoolean()).isTrue();
        } finally {
            server.stop(0);
        }
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<io.micrometer.tracing.Tracer> emptyTracer() {
        ObjectProvider<io.micrometer.tracing.Tracer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
