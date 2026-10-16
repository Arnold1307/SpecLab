package de.acme.speclab.approval.application;

import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.approval.api.ApprovalView;
import de.acme.speclab.approval.domain.Approval;
import de.acme.speclab.approval.infrastructure.Gate1ApprovalRepository;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

// Hinweis zu den Abweichungen vom task-2-brief.md-Codebeispiel (siehe task-2-report.md für
// Details): StageService.transitionTo(...) existiert nicht – der tatsächliche system-getriebene
// Stage-Wechsel heißt StageService.systemMove(workItemId, to, personaId, reason). SpecVersion hat
// kein getWorkItem(), nur getWorkItemId(). Die Persona kommt an der REST-Grenze nur als
// PersonaView (X-Persona-Header) herein, nicht als gemanagte JPA-Entity – recordApproval(UUID,
// Role, String, String) löst Spec-Version und Person deshalb selbst über EntityManager.getReference
// auf (beide Typen sind über @NamedInterface("domain") aus den jeweiligen Modulen freigegeben).
@Service
@Transactional
public class ApprovalService implements Gate1Approvals {
    private final Gate1ApprovalRepository approvals;
    private final StageService stages;
    private final EntityManager em;

    public ApprovalService(Gate1ApprovalRepository approvals, StageService stages, EntityManager em) {
        this.approvals = approvals;
        this.stages = stages;
        this.em = em;
    }

    @Override
    public void recordApproval(UUID specVersionId, Role role, String personaId, String comment) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        recordApproval(spec, role, persona, comment);
    }

    public void recordApproval(SpecVersion spec, Role role, Persona persona, String comment) {
        var existing = approvals.findBySpecVersionIdAndPersonaId(spec.getId(), persona.getId());
        if (existing.isPresent()) {
            throw new DomainRuleViolation("Sie haben diese Spec bereits freigegeben");
        }
        var approval = new Approval(spec, role, persona);
        approval.setComment(comment == null ? "" : comment);
        approvals.save(approval);
        checkGate1Complete(spec, persona);
    }

    @Override
    public void recordAudit(UUID specVersionId, Role role, String personaId, String comment) {
        if (approvals.findBySpecVersionIdAndPersonaId(specVersionId, personaId).isPresent()) return;
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona persona = em.getReference(Persona.class, personaId);
        var approval = new Approval(spec, role, persona);
        approval.setComment(comment == null ? "" : comment);
        approvals.save(approval);
        // Bewusst kein checkGate1Complete(...) hier: das review-Modul bleibt für seinen eigenen
        // Freigabe-Fluss die alleinige Quelle der Stage-Übergänge (siehe task-2-brief.md,
        // Abschnitt "ReviewService Integration").
    }

    private void checkGate1Complete(SpecVersion spec, Persona triggeredBy) {
        var allApprovals = approvals.findBySpecVersionId(spec.getId());
        var re = allApprovals.stream().anyMatch(a -> a.getRole() == Role.RE);
        var dev = allApprovals.stream().anyMatch(a -> a.getRole() == Role.DEV);

        if (re && dev) {
            stages.systemMove(spec.getWorkItemId(), Stage.APPROVED, triggeredBy.getId(),
                    "Gate 1: RE + DEV haben freigegeben");
        }
    }

    public List<Approval> getApprovalsFor(SpecVersion spec) {
        return approvals.findBySpecVersionId(spec.getId());
    }

    /** Für die REST-Schicht: mappt bereits hier auf DTOs, weil open-in-view=false ist
        (application.yml) – außerhalb dieser @Transactional-Methode wäre approval.getPersona()
        eine LazyInitializationException. */
    @Transactional(readOnly = true)
    public List<ApprovalView> approvalsFor(UUID specVersionId) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        return getApprovalsFor(spec).stream().map(ApprovalView::from).toList();
    }
}
