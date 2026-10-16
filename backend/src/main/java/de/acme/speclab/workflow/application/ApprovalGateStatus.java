package de.acme.speclab.workflow.application;

// Approval state of the instance's current stage. Counts only APPROVED decisions made since the
// stage was entered (spec §8.1: REJECTED and ABSTAIN never satisfy the gate).
public record ApprovalGateStatus(String stage, int requiredApprovals, long approvedCount) {

    public boolean met() {
        return approvedCount >= requiredApprovals;
    }
}
