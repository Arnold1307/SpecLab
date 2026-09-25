package de.acme.speclab.approval;

import de.acme.speclab.shared.Role;

import java.util.UUID;

/**
 * Öffentliches Modul-Interface für die Gate-1-Freigabe (RE + DEV). Andere Module (z. B.
 * {@code review}) sprechen ausschließlich über dieses Interface mit dem approval-Modul, nie
 * mit {@code approval.application.ApprovalService} direkt (Spring-Modulith-Grenze).
 */
public interface Gate1Approvals {

    /**
     * Zeichnet eine Freigabe auf. Löst 409 ({@link de.acme.speclab.shared.DomainRuleViolation})
     * aus, wenn dieselbe Person dieselbe Spec-Version bereits freigegeben hat. Sobald sowohl RE
     * als auch DEV freigegeben haben, wird das zugehörige WorkItem automatisch nach
     * {@link de.acme.speclab.shared.Stage#APPROVED} verschoben.
     */
    void recordApproval(UUID specVersionId, Role role, String personaId, String comment);

    /**
     * Reine Audit-Aufzeichnung ohne Gate-1-Prüfung/Stage-Wechsel – für Module, die ihre eigene
     * Freigabe-Logik behalten (siehe {@code review.application.ReviewService}) und die neue
     * gate1_approval-Tabelle nur zusätzlich als Protokoll mitführen wollen. Ruhig bei
     * Doppel-Aufruf (keine Exception), weil es hier nur um Nebenwirkungsfreiheit geht.
     */
    void recordAudit(UUID specVersionId, Role role, String personaId, String comment);
}
