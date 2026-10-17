package de.acme.speclab.identity.application;

import de.acme.speclab.shared.DomainRuleViolation;

/**
 * Account input the caller must correct (unknown persona, wrong current password, too-short new
 * password). The identity controllers map it to 400; it stays a {@link DomainRuleViolation} so other
 * callers see the same rule-violation type as for conflicts (which map to 409).
 */
public class InvalidAccountInput extends DomainRuleViolation {
    public InvalidAccountInput(String message) { super(message); }
}
