package de.acme.speclab.review.application;

import de.acme.speclab.review.domain.Approval;
import de.acme.speclab.shared.Role;
import io.github.arnold1307.rulewright.Requires;
import io.github.arnold1307.rulewright.Rule;

import java.util.List;

/**
 * Rules for Gate 1 review outcome and missing roles (REVIEWER + PO).
 * Checked by ApprovalPolicyContractTest. Changed only on explicit request, never to make a test pass.
 */
public interface ApprovalPolicyContract {

    @Requires("#approvals != null")
    @Rule(id = "GATE1-1", text = "Any change request yields CHANGES_REQUESTED",
            holds = "#result != null and (!(#approvals.?[!approved].size() > 0) or #result.name() == 'CHANGES_REQUESTED')")
    @Rule(id = "GATE1-2", text = "Without change requests, APPROVED holds iff both REVIEWER and PO approved",
            holds = "#result != null and ((#approvals.?[!approved].size() > 0)"
                    + " or (#result.name() == 'APPROVED') == (#approvals.?[approved and role.name() == 'REVIEWER'].size() > 0"
                    + " and #approvals.?[approved and role.name() == 'PO'].size() > 0))")
    @Rule(id = "GATE1-3", text = "Without change requests or complete approvals, outcome is PENDING",
            holds = "#result != null and ((#approvals.?[!approved].size() > 0)"
                    + " or (#approvals.?[approved and role.name() == 'REVIEWER'].size() > 0"
                    + " and #approvals.?[approved and role.name() == 'PO'].size() > 0)"
                    + " or #result.name() == 'PENDING')")
    ApprovalPolicy.Outcome outcome(List<Approval> approvals);

    @Requires("#approvals != null")
    @Rule(id = "GATE1-4", text = "REVIEWER is missing iff no approved REVIEWER entry exists",
            holds = "#result != null and #result.contains(T(de.acme.speclab.shared.Role).REVIEWER)"
                    + " == (#approvals.?[approved and role.name() == 'REVIEWER'].size() == 0)")
    @Rule(id = "GATE1-5", text = "PO is missing iff no approved PO entry exists",
            holds = "#result != null and #result.contains(T(de.acme.speclab.shared.Role).PO)"
                    + " == (#approvals.?[approved and role.name() == 'PO'].size() == 0)")
    @Rule(id = "GATE1-6", text = "Missing roles contain only unique REVIEWER/PO entries",
            holds = "#result != null and #unique(#result) and #result.size() <= 2"
                    + " and #result.?[name() != 'REVIEWER' and name() != 'PO'].isEmpty()")
    List<Role> missingRoles(List<Approval> approvals);
}
