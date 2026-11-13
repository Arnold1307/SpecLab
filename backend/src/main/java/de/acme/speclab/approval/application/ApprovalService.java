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
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPersonaApproved(UUID specVersionId, String personaId) {
        return approvals.findBySpecVersionIdAndPersonaId(specVersionId, personaId).isPresent();
    }

    // Q-1: Gate 1 ist vollständig, wenn ein Reviewer und ein PO freigegeben haben (WORKFLOW.md).
    // Q-3: Die Stufe wird auf APPROVED gesetzt, IMPLEMENTATION folgt erst mit der Empfangsbestätigung.
    private void checkGate1Complete(SpecVersion spec, Persona triggeredBy) {
        var allApprovals = approvals.findBySpecVersionId(spec.getId());
        var reviewer = allApprovals.stream().anyMatch(a -> a.getRole() == Role.REVIEWER);
        var po = allApprovals.stream().anyMatch(a -> a.getRole() == Role.PO);

        if (reviewer && po) {
            stages.systemMove(spec.getWorkItemId(), Stage.APPROVED, triggeredBy.getId(),
                    "Gate 1: Reviewer + PO haben freigegeben");
        }
    }

    public List<Approval> getApprovalsFor(SpecVersion spec) {
        return approvals.findBySpecVersionId(spec.getId());
    }

    @Transactional(readOnly = true)
    public List<ApprovalView> approvalViewsFor(UUID specVersionId) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        return getApprovalsFor(spec).stream().map(ApprovalView::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<de.acme.speclab.approval.Gate1ApprovalView> approvalsFor(UUID specVersionId) {
        return approvals.findBySpecVersionId(specVersionId).stream()
                .map(a -> new de.acme.speclab.approval.Gate1ApprovalView(a.getId(), specVersionId, a.getRole().name(),
                        a.getPersona().getId(), a.getComment(),
                        a.getApprovedAt().atZone(java.time.ZoneId.systemDefault()).toInstant()))
                .toList();
    }
}
