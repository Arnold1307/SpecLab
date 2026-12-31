package de.acme.speclab.spec.infrastructure;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.domain.SpecVersion;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** WS-25 T2/T3 (AK-2): Inhalt des eingereihten spec.approved. Der Versand wird in SpecEventOutboxRelayTest geprüft. */
class SpecApprovedEventPublisherTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-11-25T20:00:00Z"), ZoneOffset.UTC);

    private SpecEventOutbox outbox;
    private SpecVersionRepository repo;
    private WorkItems workItems;
    private SpecApprovedEventPublisher publisher;
    private UUID workItemId;

    @BeforeEach
    void setUp() {
        outbox = mock(SpecEventOutbox.class);
        repo = mock(SpecVersionRepository.class);
        workItems = mock(WorkItems.class);
        publisher = new SpecApprovedEventPublisher(repo, workItems, emptyTracer(), outbox, FIXED_CLOCK, "speclab-test");
        workItemId = UUID.randomUUID();
    }

    private SpecVersion version(String author) {
        SpecVersion v = new SpecVersion(workItemId, 3);
        v.setTexts("Warum", "Was", "Design");
        if (author != null) v.recordAuthorIfAbsent(author);
        when(repo.findById(v.getId())).thenReturn(Optional.of(v));
        WorkItemView item = mock(WorkItemView.class);
        when(item.key()).thenReturn("SPEC-42");
        when(workItems.getById(workItemId)).thenReturn(item);
        return v;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> enqueuedEnvelope(UUID expectedSpecVersion) {
        ArgumentCaptor<UUID> eventId = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<Map<String, Object>> envelope = ArgumentCaptor.forClass(Map.class);
        verify(outbox).enqueue(eventId.capture(), eq(expectedSpecVersion), eq("spec.approved"), envelope.capture());
        assertThat(envelope.getValue().get("event_id")).isEqualTo(eventId.getValue().toString());
        return envelope.getValue();
    }

    @Test
    void approvedByIsTheApproverNotTheAuthor() {
        SpecVersion v = version("persona-a");

        publisher.onSpecApproved(new SpecApproved(workItemId, v.getId(), "persona-b"));

        Map<String, Object> env = enqueuedEnvelope(v.getId());
        Map<String, Object> payload = payload(env);
        assertThat(payload.get("approved_by")).isEqualTo("persona-b");
        assertThat(payload).doesNotContainKey("self_approved");
        assertThat(env.get("event_type")).isEqualTo("spec.approved");
        assertThat(env.get("occurred_at")).isEqualTo("2026-11-25T20:00:00Z");
        assertThat((String) env.get("trace_id")).matches("^[0-9a-f]{32}$");
        assertThat(env.get("source")).isEqualTo(Map.of("system", "speclab", "instance", "speclab-test"));
        assertThat(specRef(env).get("ref")).isEqualTo("SPEC-42");
        assertThat(specRef(env).get("version")).isEqualTo(3);
        assertThat((String) specRef(env).get("checksum")).matches("^sha256:[0-9a-f]{64}$");
        assertThat(payload.get("spec_version_id")).isEqualTo(v.getId().toString());
    }

    @Test
    void selfApprovalIsMarked() {
        SpecVersion v = version("persona-a");

        publisher.onSpecApproved(new SpecApproved(workItemId, v.getId(), "persona-a"));

        Map<String, Object> payload = payload(enqueuedEnvelope(v.getId()));
        assertThat(payload.get("approved_by")).isEqualTo("persona-a");
        assertThat(payload.get("self_approved")).isEqualTo(true);
    }

    @Test
    void queuesNothingWithoutApprover() {
        SpecVersion v = version("persona-a");

        publisher.onSpecApproved(new SpecApproved(workItemId, v.getId(), null));
        publisher.onSpecApproved(new SpecApproved(workItemId, v.getId(), "  "));

        verifyNoInteractions(outbox);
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

    @SuppressWarnings("unchecked")
    private static Map<String, Object> payload(Map<String, Object> env) {
        return (Map<String, Object>) env.get("payload");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> specRef(Map<String, Object> env) {
        return (Map<String, Object>) env.get("spec_ref");
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<io.micrometer.tracing.Tracer> emptyTracer() {
        ObjectProvider<io.micrometer.tracing.Tracer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
