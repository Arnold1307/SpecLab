package de.acme.speclab.feature.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import io.github.arnold1307.rulewright.Requires;
import io.github.arnold1307.rulewright.ThrowsWhen;

/**
 * Rules for manual board moves in SpecLab.
 * Checked by StageRulesContractTest. Changed only on explicit request, never to make a test pass.
 */
public interface StageRulesContract {

    @Requires({"#from != null", "#to != null", "#role != null"})
    @ThrowsWhen(id = "STAGE-1", text = "The board is read-only for the PO role",
            when = "#role.name() == 'PO'", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-2", text = "A card cannot be moved to the same column",
            when = "#from == #to", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-3", text = "Cards enter approval only via submit for approval",
            when = "#to.name() == 'APPROVAL'", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-4", text = "Cards return to draft only via request changes",
            when = "#to.name() == 'DRAFT'", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-5", text = "Manual moves require Gate 1 delivery stages",
            when = "!#from.isDelivery()", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-6", text = "Production is reached only with a release",
            when = "#to.name() == 'PRODUCTION'", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-7", text = "Forward moves to staging require deploy to staging",
            when = "#to.ordinal() > #from.ordinal() and #to.name() == 'STAGING'", exception = DomainRuleViolation.class)
    @ThrowsWhen(id = "STAGE-8", text = "Moving backwards requires a non-blank reason",
            when = "#to.ordinal() < #from.ordinal() and (#reason == null or #reason.isBlank())",
            exception = DomainRuleViolation.class)
    void checkManualMove(Stage from, Stage to, Role role, String reason);
}
