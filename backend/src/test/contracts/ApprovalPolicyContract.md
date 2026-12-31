# Contract ApprovalPolicyContract

## missingRoles(List approvals): List

- Requires: `#approvals != null`
- GATE1-4 REVIEWER is missing iff no approved REVIEWER entry exists: `#result != null and #result.contains(T(de.acme.speclab.shared.Role).REVIEWER) == (#approvals.?[approved and role.name() == 'REVIEWER'].size() == 0)`
- GATE1-5 PO is missing iff no approved PO entry exists: `#result != null and #result.contains(T(de.acme.speclab.shared.Role).PO) == (#approvals.?[approved and role.name() == 'PO'].size() == 0)`
- GATE1-6 Missing roles contain only unique REVIEWER/PO entries: `#result != null and #unique(#result) and #result.size() <= 2 and #result.?[name() != 'REVIEWER' and name() != 'PO'].isEmpty()`

## outcome(List approvals): Outcome

- Requires: `#approvals != null`
- GATE1-1 Any change request yields CHANGES_REQUESTED: `#result != null and (!(#approvals.?[!approved].size() > 0) or #result.name() == 'CHANGES_REQUESTED')`
- GATE1-2 Without change requests, APPROVED holds iff both REVIEWER and PO approved: `#result != null and ((#approvals.?[!approved].size() > 0) or (#result.name() == 'APPROVED') == (#approvals.?[approved and role.name() == 'REVIEWER'].size() > 0 and #approvals.?[approved and role.name() == 'PO'].size() > 0))`
- GATE1-3 Without change requests or complete approvals, outcome is PENDING: `#result != null and ((#approvals.?[!approved].size() > 0) or (#approvals.?[approved and role.name() == 'REVIEWER'].size() > 0 and #approvals.?[approved and role.name() == 'PO'].size() > 0) or #result.name() == 'PENDING')`
