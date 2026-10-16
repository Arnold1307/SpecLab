package de.acme.speclab.shared;

public class DomainRuleViolation extends RuntimeException {
    public DomainRuleViolation(String message) { super(message); }
    public DomainRuleViolation(String message, Throwable cause) { super(message, cause); }
}
