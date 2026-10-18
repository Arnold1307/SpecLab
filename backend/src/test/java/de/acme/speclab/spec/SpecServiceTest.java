package de.acme.speclab.spec;

import org.springframework.test.annotation.DirtiesContext;
import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.DecisionsChanged;
import de.acme.speclab.spec.application.*;
import de.acme.speclab.spec.application.SpecView.VersionRef;
import de.acme.speclab.workshop.application.WorkshopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(TestcontainersConfig.class)
class SpecServiceTest {
    static final PersonaView LENA = new PersonaView("lena", "Lena", Role.RE, "#4f46e5");

    @Autowired WorkItemService items;
    @Autowired WorkshopService workshop;
    @Autowired SpecGenerationService generation;
    @Autowired SpecService specs;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcClient jdbc;
    UUID workItemId;

    @BeforeEach
    void prepare() {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE demo_jira_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        workItemId = items.createFromTicket("PROJ-347", LENA).id();
        var s = workshop.start("PROJ-347", LENA);
        var q = workshop.nextQuestion(s.id(), LENA).question().id();
        workshop.recordAnswer(s.id(), q, "Stripe und PayPal", LENA);
        workshop.nextQuestion(s.id(), LENA);
    }

    @Test
    void generatesVersionOneWithRequirementsScenariosAndTasks() {
        List<String> status = new ArrayList<>();
        SpecView v = generation.generate("PROJ-347", LENA, status::add);
        assertThat(v.versionNo()).isEqualTo(1);
        assertThat(v.status()).isEqualTo("DRAFT");
        assertThat(v.requirements()).hasSize(3);
        assertThat(v.requirements().get(0).scenarios()).isNotEmpty();
        assertThat(v.tasks()).hasSize(6);
        assertThat(status).isNotEmpty();
        assertThat(items.get("PROJ-347").stageHint()).isEqualTo("Spec-Entwurf v1");
        var provenance = specs.provenanceOf(workItemId);
        assertThat(provenance).hasSize(1);
        assertThat(provenance.getFirst().authorPersonaId()).isEqualTo("lena");
        assertThat(provenance.getFirst().authorName()).isNotBlank();
        assertThat(provenance.getFirst().content()).contains("## Why", "### Requirement:", "#### Scenario:");
    }

    @Test
    void generationWithoutAnyDecisionIsRejected() {
        jdbc.sql("DELETE FROM decision").update();
        assertThatThrownBy(() -> generation.generate("PROJ-347", LENA, s -> {}))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Bitte zuerst in der Werkstatt mindestens eine Frage beantworten.");
    }

    @Test
    void regenerationKeepsManualScenariosAndClearsOutdated() {
        SpecView v1 = generation.generate("PROJ-347", LENA, s -> {});
        UUID reqId = v1.requirements().get(0).id();
        specs.addScenario(v1.id(), new ScenarioInput(reqId, "Manuell", "a", "b", "c"));
        events.publishEvent(new DecisionsChanged(workItemId));
        assertThat(specs.get(v1.id()).outdated()).isTrue();
        SpecView again = generation.generate("PROJ-347", LENA, s -> {});
        assertThat(again.id()).isEqualTo(v1.id());
        assertThat(again.outdated()).isFalse();
        assertThat(again.requirements().stream().flatMap(r -> r.scenarios().stream()))
                .anyMatch(s -> s.title().equals("Manuell") && s.origin().equals("MANUAL"));
    }

    @Test
    void changesRequestedCreatesDraftCopyAndSupersedesOld() {
        SpecView v1 = generation.generate("PROJ-347", LENA, s -> {});
        jdbc.sql("UPDATE spec_version SET status = 'IN_REVIEW' WHERE id = :id").param("id", v1.id()).update();
        tx.executeWithoutResult(s -> events.publishEvent(new ChangesRequested(workItemId, v1.id(), "tom", "Grenze fehlt")));
        SpecView v2 = specs.current("PROJ-347");
        assertThat(v2.versionNo()).isEqualTo(2);
        assertThat(v2.status()).isEqualTo("DRAFT");
        assertThat(v2.requirements()).hasSize(v1.requirements().size());
        assertThat(specs.get(v1.id()).status()).isEqualTo("SUPERSEDED");
        assertThat(specs.get(v1.id()).changesRequested()).isTrue();
        assertThat(v2.versions()).extracting(VersionRef::versionNo).containsExactly(1, 2);
    }

    @Test
    void inReviewVersionIsImmutable() {
        SpecView v1 = generation.generate("PROJ-347", LENA, s -> {});
        jdbc.sql("UPDATE spec_version SET status = 'IN_REVIEW' WHERE id = :id").param("id", v1.id()).update();
        assertThatThrownBy(() -> specs.addTask(v1.id(), "Neu"))
                .hasMessage("Diese Version ist eingereicht und kann nicht mehr bearbeitet werden.");
    }
}
