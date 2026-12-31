package de.acme.speclab.approval;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.approval.application.ApprovalService;
import de.acme.speclab.approval.infrastructure.Gate1ApprovalRepository;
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

// Hinweis zu Abweichungen vom task-2-brief.md-Codebeispiel (siehe task-2-report.md):
// - StageService braucht selbst StageRules (@Component) und Gate1ApprovalRepository/
//   WorkItemRepository/StageTransitionRepository (Spring-Data-Repos, unter @DataJpaTest ohnehin
//   automatisch verfügbar) -> StageRules.class ergänzt, sonst schlägt das Erzeugen der
//   StageService-Bean fehl.
// - WorkItem/SpecVersion-Konstruktion identisch zu ReleaseRepositoryTest (Task 1):
//   WorkItem.fromTicket(...) statt Konstruktor, SpecVersion(workItemId, versionNo).
// - Persona hat nur einen protected No-Arg-Konstruktor (JPA) und keinen öffentlichen
//   (id, name, role, avatarColor)-Konstruktor; "new Persona(...)" aus dem Brief compiliert nicht.
//   db/fixtures/V2__seed.sql seedet bereits lena/RE, tom/DEV, sara/QA, paul/PO für jede Testcontainers-
//   Instanz (Flyway läuft automatisch), daher hier per findById(...) statt Neuanlage verwendet.
// - org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest (Spring Boot 4.1.1 hat
//   @DataJpaTest/TestEntityManager in ein eigenes Artefakt verschoben, siehe task-1-report.md).
@DataJpaTest
@Import({TestcontainersConfig.class, ApprovalService.class, StageService.class, StageRules.class})
class ApprovalServiceTest {
    @Autowired ApprovalService approvals;
    @Autowired SpecVersionRepository specs;
    @Autowired Gate1ApprovalRepository approvalRepo;
    @Autowired PersonaRepository personas;
    @Autowired WorkItemRepository workItems;

    // Q-1 (Entscheidung 13.11.2026): Gate 1 ist vollständig, wenn ein Reviewer UND ein PO freigegeben haben.
    @Test
    void gate1CompletesWithReviewerAndPoAndStopsAtApproved() {
        var reviewer = personas.findById("rita").orElseThrow();
        var po = personas.findById("paul").orElseThrow();

        var item = workItems.save(WorkItem.fromTicket("PROJ-999", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        approvals.recordApproval(spec, Role.REVIEWER, reviewer, "Ok");
        assertThat(item.getStage()).isNotEqualTo(Stage.APPROVED);

        approvals.recordApproval(spec, Role.PO, po, "Ok");
        // Q-3: nach Gate 1 steht die Spec auf APPROVED; IMPLEMENTATION setzt erst die Empfangsbestätigung.
        assertThat(item.getStage()).isEqualTo(Stage.APPROVED);
    }

    @Test
    void reAndDevAloneDoNotCompleteGate1() {
        var re = personas.findById("lena").orElseThrow();
        var dev = personas.findById("tom").orElseThrow();

        var item = workItems.save(WorkItem.fromTicket("PROJ-996", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        approvals.recordApproval(spec, Role.RE, re, "Ok");
        approvals.recordApproval(spec, Role.DEV, dev, "Ok");
        assertThat(item.getStage()).isNotEqualTo(Stage.APPROVED);
        assertThat(item.getStage()).isNotEqualTo(Stage.IMPLEMENTATION);
    }

    @Test
    void rejectsDoubleApproval() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-998", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        approvals.recordApproval(spec, Role.RE, re, "Ok");
        assertThatThrownBy(() -> approvals.recordApproval(spec, Role.RE, re, "Nein"))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("bereits freigegeben");
    }

    @Test
    void storesCommentAndTimestamp() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-997", "Test Feature", "Test", "FEATURE", "HIGH", "test", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        approvals.recordApproval(spec, Role.RE, re, "Code review done, looks good");

        var saved = approvalRepo.findBySpecVersionIdAndPersonaId(spec.getId(), re.getId()).orElseThrow();
        assertThat(saved.getComment()).isEqualTo("Code review done, looks good");
        assertThat(saved.getApprovedAt()).isNotNull();
    }
}
