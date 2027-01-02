package de.acme.speclab.review.application;

import de.acme.speclab.review.domain.Approval;
import de.acme.speclab.shared.Role;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class ApprovalPolicy implements ApprovalPolicyContract {
    public enum Outcome { PENDING, APPROVED, CHANGES_REQUESTED }
    // Q-1: Gate 1 braucht einen Reviewer und einen PO (RE und DEV allein reichen nicht).
    static final List<Role> REQUIRED = List.of(Role.REVIEWER, Role.PO);

    @Override
    public Outcome outcome(List<Approval> approvals) {
        if (approvals.stream().anyMatch(a -> !a.isApproved())) return Outcome.CHANGES_REQUESTED;
        return missingRoles(approvals).isEmpty() ? Outcome.APPROVED : Outcome.PENDING;
    }

    @Override
    public List<Role> missingRoles(List<Approval> approvals) {
        return REQUIRED.stream().filter(r -> approvals.stream().noneMatch(a -> a.isApproved() && a.getRole() == r)).toList();
    }
}
