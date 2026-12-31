package de.acme.speclab.review.application;

import de.acme.speclab.review.domain.Approval;
import de.acme.speclab.shared.Role;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class ApprovalPolicy implements ApprovalPolicyContract {
    public enum Outcome { PENDING, APPROVED, CHANGES_REQUESTED }
    static final List<Role> REQUIRED = List.of(Role.RE, Role.DEV);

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
