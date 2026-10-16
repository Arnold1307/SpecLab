package de.acme.speclab.acceptance.application;

import de.acme.speclab.acceptance.api.AcceptanceView;
import de.acme.speclab.acceptance.domain.Acceptance;
import de.acme.speclab.acceptance.infrastructure.AcceptanceRepository;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// Hinweis zu den Abweichungen vom task-3-brief.md-Codebeispiel (siehe task-3-report.md für
// Details): StageService.transitionTo(...) existiert nicht - der tatsächliche system-getriebene
// Stage-Wechsel heißt StageService.systemMove(workItemId, to, personaId, reason). SpecVersion hat
// kein getWorkItem(), nur getWorkItemId(); die Prüfung "ist die Spec in IN_ACCEPTANCE" läuft
// deshalb über die neu ergänzte StageService.currentStage(workItemId). Die Persona kommt an der
// REST-Grenze nur als PersonaView (X-Persona-Header) herein, nicht als gemanagte JPA-Entity -
// accept(UUID, Role, String, String)/requestRetest(UUID, Role, String, String) lösen Spec-Version
// und Person deshalb selbst über EntityManager.getReference auf (beide Typen sind über
// @NamedInterface("domain") aus den jeweiligen Modulen freigegeben) - exakt dasselbe Muster wie
// ApprovalService in Task 2.
@Service
@Transactional
public class AcceptanceService {
    private final AcceptanceRepository acceptances;
    private final StageService stages;
    private final EntityManager em;

    public AcceptanceService(AcceptanceRepository acceptances, StageService stages, EntityManager em) {
        this.acceptances = acceptances;
        this.stages = stages;
        this.em = em;
    }

    public void accept(UUID specVersionId, Role role, String personaId, String comment) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        accept(spec, role, persona, comment);
    }

    public void accept(SpecVersion spec, Role role, Persona persona, String comment) {
        if (stages.currentStage(spec.getWorkItemId()) != Stage.IN_ACCEPTANCE) {
            throw new DomainRuleViolation("Spec ist nicht in Abnahme");
        }
        var existing = acceptances.findBySpecVersionIdAndPersonaId(spec.getId(), persona.getId());
        if (existing.isPresent()) {
            throw new DomainRuleViolation("Sie haben diese Spec bereits akzeptiert");
        }
        var acceptance = new Acceptance(spec, role, persona);
        acceptance.setStatus(Acceptance.Status.ACCEPTED);
        acceptance.setComment(comment == null ? "" : comment);
        acceptance.setAcceptedAt(LocalDateTime.now());
        acceptances.save(acceptance);
        checkGate2Complete(spec, persona);
    }

    public void requestRetest(UUID specVersionId, Role role, String personaId, String reason) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        requestRetest(spec, role, persona, reason);
    }

    public void requestRetest(SpecVersion spec, Role role, Persona persona, String reason) {
        var existing = acceptances.findBySpecVersionIdAndPersonaId(spec.getId(), persona.getId());
        if (existing.isEmpty()) {
            throw new NotFoundException("Abnahme nicht gefunden");
        }
        var acceptance = existing.get();
        acceptance.setStatus(Acceptance.Status.RETEST_NEEDED);
        acceptance.setRetestReason(reason);
        acceptances.save(acceptance);

        // Spec zurück zu DEMO_DONE, Demo kann neu starten - bewusst ohne vorherige Stage-Prüfung
        // (anders als accept()): requestRetest() kann aus jeder Stage heraus aufgerufen werden.
        stages.systemMove(spec.getWorkItemId(), Stage.DEMO_DONE, persona.getId(), reason);
    }

    private void checkGate2Complete(SpecVersion spec, Persona triggeredBy) {
        var allAcceptances = acceptances.findBySpecVersionId(spec.getId());
        var qa = allAcceptances.stream().filter(a -> a.getRole() == Role.QA).findAny();
        var re = allAcceptances.stream().filter(a -> a.getRole() == Role.RE).findAny();

        if (qa.isPresent() && re.isPresent() &&
            qa.get().getStatus() == Acceptance.Status.ACCEPTED &&
            re.get().getStatus() == Acceptance.Status.ACCEPTED) {
            stages.systemMove(spec.getWorkItemId(), Stage.ACCEPTED, triggeredBy.getId(),
                    "Gate 2: QA + RE haben abgenommen");
        }
    }

    public List<Acceptance> getAcceptancesFor(SpecVersion spec) {
        return acceptances.findBySpecVersionId(spec.getId());
    }

    /** Für die REST-Schicht: mappt bereits hier auf DTOs, weil open-in-view=false ist
        (application.yml) - außerhalb dieser @Transactional-Methode wäre acceptance.getPersona()
        eine LazyInitializationException. */
    @Transactional(readOnly = true)
    public List<AcceptanceView> acceptancesFor(UUID specVersionId) {
        return acceptances.findBySpecVersionId(specVersionId).stream().map(AcceptanceView::from).toList();
    }
}
