# Contract StageRulesContract

## checkManualMove(Stage from, Stage to, Role role, String reason): void

- Requires: `#from != null`
- Requires: `#to != null`
- Requires: `#role != null`
- STAGE-1 The board is read-only for the PO role: `DomainRuleViolation` when `#role.name() == 'PO'`
- STAGE-2 A card cannot be moved to the same column: `DomainRuleViolation` when `#from == #to`
- STAGE-3 Cards enter approval only via submit for approval: `DomainRuleViolation` when `#to.name() == 'APPROVAL'`
- STAGE-4 Cards return to draft only via request changes: `DomainRuleViolation` when `#to.name() == 'DRAFT'`
- STAGE-5 Manual moves require Gate 1 delivery stages: `DomainRuleViolation` when `!#from.isDelivery()`
- STAGE-6 Production is reached only with a release: `DomainRuleViolation` when `#to.name() == 'PRODUCTION'`
- STAGE-7 Forward moves to staging require deploy to staging: `DomainRuleViolation` when `#to.ordinal() > #from.ordinal() and #to.name() == 'STAGING'`
- STAGE-8 Moving backwards requires a non-blank reason: `DomainRuleViolation` when `#to.ordinal() < #from.ordinal() and (#reason == null or #reason.isBlank())`
