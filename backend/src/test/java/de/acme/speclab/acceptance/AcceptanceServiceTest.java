package de.acme.speclab.acceptance;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.acceptance.application.AcceptanceService;
import de.acme.speclab.acceptance.infrastructure.AcceptanceRepository;
import de.acme.speclab.feature.application.StageRules;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Hinweis zu Abweichungen vom task-3-brief.md-Codebeispiel (siehe task-3-report.md):
// - StageService braucht selbst StageRules (@Component) und WorkItemRepository/
//   StageTransitionRepository (Spring-Data-Repos, unter @DataJpaTest ohnehin automatisch
//   verfügbar) -> StageRules.class ergänzt, sonst schlägt das Erzeugen der StageService-Bean fehl
//   (identisch zu ApprovalServiceTest, Task 2).
// - StageService.systemMove(id, to, personaId, reason) braucht 4 statt 3 Argumente (der Brief
//   ruft "stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "test")" mit nur 3 auf) -> hier
//   "lena" als personaId ergänzt.
// - WorkItem/SpecVersion-Konstruktion identisch zu ApprovalServiceTest: WorkItem.fromTicket(...)
//   statt Konstruktor, SpecVersion(workItemId, versionNo).
// - Persona hat nur einen protected No-Arg-Konstruktor (JPA); "new Persona(...)" aus dem Brief
//   compiliert nicht. db/fixtures/V2__seed.sql seedet bereits lena/RE, tom/DEV, sara/QA, paul/PO für
//   jede Testcontainers-Instanz -> hier per personas.findById(...) statt Neuanlage verwendet.
// - retestRequestGoesBackToDemoDone: der Brief ruft requestRetest(...) auf, OHNE vorher accept(...)
//   aufzurufen - aber AcceptanceService.requestRetest(...) wirft laut Brief selbst
//   NotFoundException, wenn für diese Person noch keine Acceptance existiert. Ein direkter Aufruf
//   ohne vorherigen accept(...) würde also fehlschlagen. Ergänzt einen vorangehenden
//   acceptances.accept(spec, Role.QA, qa, "Ok")-Aufruf, damit der Retest-Datensatz existiert -
//   die eigentliche Prüfung des Tests (Stage geht zurück auf DEMO_DONE) bleibt unverändert.
@DataJpaTest
@Import({TestcontainersConfig.class, AcceptanceService.class, StageService.class, StageRules.class})
class AcceptanceServiceTest {
    @Autowired AcceptanceService acceptances;
    @Autowired SpecVersionRepository specs;
    @Autowired AcceptanceRepository acceptanceRepo;
    @Autowired StageService stages;
    @Autowired PersonaRepository personas;
    @Autowired WorkItemRepository workItems;

    @Test
    void transitionsToAcceptedWhenBothPass() {
        var qa = personas.findById("sara").orElseThrow();
        var re = personas.findById("lena").orElseThrow();

        var item = workItems.save(WorkItem.fromTicket("PROJ-996", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        acceptances.accept(spec, Role.QA, qa, "Ok");
        assertThat(item.getStage()).isNotEqualTo(Stage.ACCEPTED);

        acceptances.accept(spec, Role.RE, re, "Ok");
        assertThat(item.getStage()).isEqualTo(Stage.ACCEPTED);
    }

    @Test
    void retestRequestGoesBackToDemoDone() {
        var qa = personas.findById("sara").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-995", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        acceptances.accept(spec, Role.QA, qa, "Ok");
        acceptances.requestRetest(spec, Role.QA, qa, "Build-Fehler in CI");
        assertThat(item.getStage()).isEqualTo(Stage.DEMO_DONE);
    }

    @Test
    void afterRetestEveryoneAcceptsAgain() {
        var qa = personas.findById("sara").orElseThrow();
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-993", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        acceptances.accept(spec, Role.RE, re, "Ok");
        acceptances.accept(spec, Role.QA, qa, "Ok");
        acceptances.requestRetest(spec, Role.QA, qa, "Fehler gefunden");

        // Outside the acceptance stages a retest must not move the item.
        assertThatThrownBy(() -> acceptances.requestRetest(spec, Role.QA, qa, "nochmal"))
                .isInstanceOf(DomainRuleViolation.class);

        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        acceptances.accept(spec, Role.QA, qa, "Jetzt gut");
        assertThat(item.getStage()).isEqualTo(Stage.IN_ACCEPTANCE);
        acceptances.accept(spec, Role.RE, re, "Jetzt gut");
        assertThat(item.getStage()).isEqualTo(Stage.ACCEPTED);
    }

    @Test
    void rejectsDoubleAcceptance() {
        var qa = personas.findById("sara").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-994", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        acceptances.accept(spec, Role.QA, qa, "Ok");
        assertThatThrownBy(() -> acceptances.accept(spec, Role.QA, qa, "Nein"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("bereits akzeptiert");
    }
}
