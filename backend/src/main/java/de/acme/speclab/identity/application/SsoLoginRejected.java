package de.acme.speclab.identity.application;

/** The identity provider confirmed the person, but SpecLab must not open a session for them. */
public class SsoLoginRejected extends RuntimeException {

    public enum Reason { ACCOUNT_DISABLED, ACCOUNT_CONFLICT, NO_USABLE_IDENTITY }

    private final Reason reason;

    public SsoLoginRejected(Reason reason) {
        super("SSO login rejected: " + reason);
        this.reason = reason;
    }

    public Reason reason() { return reason; }
}
