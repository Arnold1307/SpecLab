package de.acme.speclab.feature;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.StageChanged;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import static de.acme.speclab.shared.Stage.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
@Transactional
class StageServiceTest {
    static final PersonaView LENA = new PersonaView("lena", "Lena", Role.RE, "#4f46e5");
    static final PersonaView TOM = new PersonaView("tom", "Tom", Role.DEV, "#0891b2");

    @Autowired WorkItemService items;
    @Autowired StageService stages;
    @Autowired TicketSystem tickets;
    @Autowired ApplicationEvents events;

    @Test
    void createFromTicketLinksTicketAndStartsInDraft() {
        WorkItemView w = items.createFromTicket("PROJ-347", LENA);
        assertThat(w.stage()).isEqualTo(DRAFT);
        assertThat(w.changeName()).isEqualTo("payment-retry-bei-fehlgeschlagenen");
        assertThat(w.stageHint()).isEqualTo("Werkstatt starten");
        assertThat(tickets.get("PROJ-347").orElseThrow().linked()).isTrue();
        assertThat(items.transitions(w.id())).hasSize(1);
    }

    @Test
    void createFromTicketTwiceIsRejected() {
        items.createFromTicket("PROJ-347", LENA);
        assertThatThrownBy(() -> items.createFromTicket("PROJ-347", LENA))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Zu PROJ-347 gibt es schon ein Feature.");
    }

    @Test
    void systemMoveWritesTransitionSyncsJiraAndPublishesEvent() {
        WorkItemView w = items.createFromTicket("PROJ-347", LENA);
        stages.systemMove(w.id(), APPROVAL, "lena", "Spec eingereicht");
        stages.systemMove(w.id(), IMPLEMENTATION, null, "Freigegeben");
        WorkItemView now = items.get("PROJ-347");
        assertThat(now.stage()).isEqualTo(IMPLEMENTATION);
        assertThat(now.ticketStatus()).isEqualTo("In Progress");
        assertThat(tickets.get("PROJ-347").orElseThrow().status()).isEqualTo("In Progress");
        assertThat(items.transitions(w.id())).hasSize(3);
        assertThat(events.stream(StageChanged.class)).hasSize(2);
    }

    @Test
    void manualMoveAppliesRules() {
        WorkItemView w = items.createFromTicket("PROJ-347", LENA);
        assertThatThrownBy(() -> stages.move("PROJ-347", IMPLEMENTATION, TOM, true, null))
                .hasMessage("Erst nach Freigabe durch RE und Dev möglich.");
        stages.systemMove(w.id(), IMPLEMENTATION, null, "Freigegeben");
        assertThat(stages.move("PROJ-347", DEV_TEST, TOM, true, null).stage()).isEqualTo(DEV_TEST);
    }

    @Test
    void unknownKeyIsNotFound() {
        assertThatThrownBy(() -> items.get("PROJ-000")).hasMessage("PROJ-000 gibt es nicht.");
    }
}
