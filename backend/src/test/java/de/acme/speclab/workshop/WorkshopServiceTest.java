package de.acme.speclab.workshop;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.DecisionsChanged;
import de.acme.speclab.workshop.application.*;
import de.acme.speclab.workshop.domain.Step;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class WorkshopServiceTest {
    static final PersonaView LENA = new PersonaView("lena", "Lena", Role.RE, "#4f46e5");
    static final PersonaView TOM = new PersonaView("tom", "Tom", Role.DEV, "#0891b2");

    @Autowired WorkItemService items;
    @Autowired WorkItems workItems;
    @Autowired WorkshopService workshop;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEvents events;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE local_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        items.createFromTicket("PROJ-347", LENA);
    }

    @Test
    void firstQuestionComesFromScriptAndIsIdempotent() {
        SessionView s = workshop.start("PROJ-347", LENA);
        TurnResult first = workshop.nextQuestion(s.id(), LENA);
        assertThat(first.question().content()).contains("Zahlungsanbieter");
        assertThat(first.question().sources()).isEmpty();
        TurnResult again = workshop.nextQuestion(s.id(), LENA);
        assertThat(again.question().id()).isEqualTo(first.question().id());
        assertThat(workshop.view(s.id()).messages()).hasSize(1);
        assertThat(workItems.get("PROJ-347").stageHint()).isEqualTo("Frage 1");
    }

    @Test
    void answeringRecordsDecisionFromActualAnswer() {
        SessionView s = workshop.start("PROJ-347", LENA);
        TurnResult q1 = workshop.nextQuestion(s.id(), LENA);
        workshop.recordAnswer(s.id(), q1.question().id(), "Nur Stripe", LENA);
        TurnResult q2 = workshop.nextQuestion(s.id(), LENA);
        assertThat(q2.decisions()).extracting(DecisionView::text).containsExactly("Nur Stripe");
        assertThat(events.stream(DecisionsChanged.class)).hasSize(1);
        SessionView v = workshop.view(s.id());
        assertThat(v.messages()).extracting(MessageView::sender).containsExactly("AI", "USER", "AI");
        assertThat(v.messages().get(1).personaName()).isEqualTo("Lena");
    }

    @Test
    void secondAnswerToSameQuestionIsRejected() {
        SessionView s = workshop.start("PROJ-347", LENA);
        UUID q = workshop.nextQuestion(s.id(), LENA).question().id();
        workshop.recordAnswer(s.id(), q, "Stripe", LENA);
        assertThatThrownBy(() -> workshop.recordAnswer(s.id(), q, "PayPal", TOM))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Diese Frage wurde gerade von Lena beantwortet.");
    }

    @Test
    void concurrentAnswersOnlyOneWins() throws Exception {
        SessionView s = workshop.start("PROJ-347", LENA);
        UUID q = workshop.nextQuestion(s.id(), LENA).question().id();
        AtomicInteger ok = new AtomicInteger(), rejected = new AtomicInteger();
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        for (PersonaView p : new PersonaView[]{LENA, TOM}) {
            pool.submit(() -> {
                go.await();
                try { workshop.recordAnswer(s.id(), q, "Antwort " + p.name(), p); ok.incrementAndGet(); }
                catch (DomainRuleViolation e) { rejected.incrementAndGet(); }
                return null;
            });
        }
        go.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        assertThat(ok.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(1);
        assertThat(workshop.view(s.id()).messages()).filteredOn(m -> m.sender().equals("USER")).hasSize(1);
    }

    @Test
    void changingStepSkipsOpenQuestionAndUpdatesHint() {
        SessionView s = workshop.start("PROJ-347", LENA);
        workshop.nextQuestion(s.id(), LENA);
        workshop.changeStep(s.id(), Step.CHALLENGE, LENA);
        TurnResult c1 = workshop.nextQuestion(s.id(), LENA);
        assertThat(c1.question().step()).isEqualTo("CHALLENGE");
        assertThat(c1.question().content()).contains("Randfall");
        assertThat(workItems.get("PROJ-347").stageHint()).isEqualTo("Prüfen 0/6");
    }

    @Test
    void cannotJumpFromUnderstandToHandover() {
        SessionView s = workshop.start("PROJ-347", LENA);
        assertThatThrownBy(() -> workshop.changeStep(s.id(), Step.HANDOVER, LENA))
                .hasMessage("Bitte die Schritte der Reihe nach gehen.");
    }

    @Test
    void openPointIsResolvedAndEditedDecisionRaisesEvent() {
        SessionView s = workshop.start("PROJ-347", LENA);
        String[] answers = {"Stripe und PayPal", "Beides", "Eigene Schicht davor"};
        for (String a : answers) {
            UUID q = workshop.nextQuestion(s.id(), LENA).question().id();
            workshop.recordAnswer(s.id(), q, a, LENA);
        }
        TurnResult t = workshop.nextQuestion(s.id(), LENA);   // bringt offenen Punkt "Doppelbestellung"
        assertThat(t.decisions()).anyMatch(d -> d.status().equals("OPEN"));
        DecisionView decided = t.decisions().get(0);
        workshop.editDecision(s.id(), decided.id(), "Stripe, PayPal und SEPA", LENA);
        assertThat(workshop.decisionsFor(workItems.get("PROJ-347").id()).get(0).text()).isEqualTo("Stripe, PayPal und SEPA");
    }
}
