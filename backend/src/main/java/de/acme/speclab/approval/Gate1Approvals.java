package de.acme.speclab.approval;

import de.acme.speclab.shared.Role;

import java.util.UUID;

public interface Gate1Approvals {
    void recordApproval(UUID specVersionId, Role role, String personaId, String comment);
    void recordAudit(UUID specVersionId, Role role, String personaId, String comment);
    boolean hasPersonaApproved(UUID specVersionId, String personaId);
    java.util.List<Gate1ApprovalView> approvalsFor(UUID specVersionId);
}
