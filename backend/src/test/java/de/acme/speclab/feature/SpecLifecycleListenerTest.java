package de.acme.speclab.feature;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static de.acme.speclab.shared.Stage.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class SpecLifecycleListenerTest {
    @Autowired WorkItemService items;
    @Autowired ApplicationEventPublisher publisher;

    @Test
    void specEventsDriveTheStage() {
        var w = items.createFromTicket("PROJ-380", new PersonaView("lena", "Lena", Role.RE, "#4f46e5"));
        UUID spec = UUID.randomUUID();
        publisher.publishEvent(new SpecSubmitted(w.id(), spec));
        assertThat(items.get("PROJ-380").stage()).isEqualTo(APPROVAL);
        publisher.publishEvent(new ChangesRequested(w.id(), spec, "tom", "Retry-Grenze fehlt"));
        assertThat(items.get("PROJ-380").stage()).isEqualTo(DRAFT);
        assertThat(items.get("PROJ-380").stageHint()).isEqualTo("Änderungen angefordert");
        publisher.publishEvent(new SpecSubmitted(w.id(), spec));
        publisher.publishEvent(new SpecApproved(w.id(), spec, "tom"));
        // Q-3: Gate 1 setzt APPROVED, nicht IMPLEMENTATION.
        assertThat(items.get("PROJ-380").stage()).isEqualTo(APPROVED);
        // IMPLEMENTATION erst mit der Empfangsbestätigung "accepted".
        publisher.publishEvent(new SpecHandoffAccepted(w.id(), spec, "SPEC-380-v1"));
        assertThat(items.get("PROJ-380").stage()).isEqualTo(IMPLEMENTATION);
    }

    @Test
    void handoffAcceptedBeforeGate1DoesNotStartImplementation() {
        var w = items.createFromTicket("PROJ-381", new PersonaView("lena", "Lena", Role.RE, "#4f46e5"));
        UUID spec = UUID.randomUUID();
        publisher.publishEvent(new SpecSubmitted(w.id(), spec));
        publisher.publishEvent(new SpecHandoffAccepted(w.id(), spec, "SPEC-381-v1"));
        assertThat(items.get("PROJ-381").stage()).isEqualTo(APPROVAL);
    }
}
