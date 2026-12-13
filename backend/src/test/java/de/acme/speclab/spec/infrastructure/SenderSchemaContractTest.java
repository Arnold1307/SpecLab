package de.acme.speclab.spec.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.spec.domain.SpecVersion;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * WS-25 AK-3: Der Sender SpecLab erzeugt spec.approved so, dass Umschlag und Payload gegen das
 * gepinnte Vertragsschema (sdlc-contracts 2.2.0, Classpath) gültig sind. Ein unbekanntes Feld
 * wird abgelehnt, und die Meldung nennt das Feld.
 */
class SenderSchemaContractTest {

    private static final String EVENT_SCHEMA = "sdlc-contracts/schemas/sdlc-event-v1.schema.json";
    private static final String SPEC_APPROVED_SCHEMA = "sdlc-contracts/schemas/payloads/spec-approved.payload.schema.json";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

    @Test
    void senderEnvelopeMatchesContract() {
        JsonNode envelope = senderEnvelope("persona-b");

        assertThat(validate(EVENT_SCHEMA, envelope)).as("Umschlag spec.approved").isEmpty();
        assertThat(validate(SPEC_APPROVED_SCHEMA, envelope.get("payload"))).as("Payload spec.approved").isEmpty();
    }

    @Test
    void selfApprovalEnvelopeMatchesContract() {
        JsonNode envelope = senderEnvelope("persona-a");

        assertThat(envelope.get("payload").get("self_approved").asBoolean()).isTrue();
        assertThat(validate(SPEC_APPROVED_SCHEMA, envelope.get("payload"))).as("Payload spec.approved").isEmpty();
    }

    @Test
    void unknownFieldFailsAndNamesTheField() {
        JsonNode payload = senderPayloadWithExtra("unbekanntes_feld");

        List<Error> errors = validate(SPEC_APPROVED_SCHEMA, payload);

        assertThat(errors).as("spec.approved mit unbekanntem Feld").isNotEmpty();
        assertThat(errors).anyMatch(e -> e.getMessage().contains("unbekanntes_feld"));
    }

    private static JsonNode senderPayloadWithExtra(String field) {
        JsonNode envelope = senderEnvelope("persona-b");
        ((com.fasterxml.jackson.databind.node.ObjectNode) envelope.get("payload")).put(field, "x");
        return envelope.get("payload");
    }

    /** Baut das Ereignis mit demselben Code wie der Produktivpfad, ohne Datenbank. */
    private static JsonNode senderEnvelope(String approvedBy) {
        UUID workItemId = UUID.randomUUID();
        SpecVersion version = new SpecVersion(workItemId, 3);
        version.setTexts("Warum", "Was", "Design");
        version.recordAuthorIfAbsent("persona-a");
        WorkItemView item = mock(WorkItemView.class);
        when(item.key()).thenReturn("SPEC-42");
        Clock clock = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.UTC);
        SpecApprovedEventPublisher publisher = new SpecApprovedEventPublisher(
                mock(SpecVersionRepository.class), mock(WorkItems.class), emptyTracer(),
                mock(SpecEventOutbox.class), clock, "speclab-test");

        Map<String, Object> envelope = publisher.buildEnvelope(
                item, version, approvedBy, "4bf92f3577b34da6a3ce929d0e0e4736", UUID.randomUUID());
        return JSON.valueToTree(envelope);
    }

    private static List<Error> validate(String classpathSchema, JsonNode instance) {
        Schema schema = REGISTRY.getSchema(SchemaLocation.of("classpath:" + classpathSchema));
        schema.initializeValidators();
        return schema.validate(instance.toString(), InputFormat.JSON,
                ctx -> ctx.executionConfig(c -> c.formatAssertionsEnabled(true)));
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<io.micrometer.tracing.Tracer> emptyTracer() {
        ObjectProvider<io.micrometer.tracing.Tracer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
