# Contract ApprovalPolicyContract

## missingRoles(List approvals): List

- Requires: `#approvals != null`
- GATE1-4 RE is missing iff no approved RE entry exists: `#result != null and #result.contains(T(de.acme.speclab.shared.Role).RE) == (#approvals.?[approved and role.name() == 'RE'].size() == 0)`
- GATE1-5 DEV is missing iff no approved DEV entry exists: `#result != null and #result.contains(T(de.acme.speclab.shared.Role).DEV) == (#approvals.?[approved and role.name() == 'DEV'].size() == 0)`
- GATE1-6 Missing roles contain only unique RE/DEV entries: `#result != null and #unique(#result) and #result.size() <= 2 and #result.?[name() != 'RE' and name() != 'DEV'].isEmpty()`

## outcome(List approvals): Outcome

- Requires: `#approvals != null`
- GATE1-1 Any change request yields CHANGES_REQUESTED: `#result != null and (!(#approvals.?[!approved].size() > 0) or #result.name() == 'CHANGES_REQUESTED')`
- GATE1-2 Without change requests, APPROVED holds iff both RE and DEV approved: `#result != null and ((#approvals.?[!approved].size() > 0) or (#result.name() == 'APPROVED') == (#approvals.?[approved and role.name() == 'RE'].size() > 0 and #approvals.?[approved and role.name() == 'DEV'].size() > 0))`
- GATE1-3 Without change requests or complete approvals, outcome is PENDING: `#result != null and ((#approvals.?[!approved].size() > 0) or (#approvals.?[approved and role.name() == 'RE'].size() > 0 and #approvals.?[approved and role.name() == 'DEV'].size() > 0) or #result.name() == 'PENDING')`
