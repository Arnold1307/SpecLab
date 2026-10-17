package de.acme.speclab.identity.application;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;
import java.util.UUID;

/**
 * Ends every session of an account. Spring Session indexes sessions by principal name, which is the
 * username ({@code SpeclabPrincipal.getName()}), stored as {@code SPRING_SESSION.PRINCIPAL_NAME}.
 */
@Component
public class SessionRevocation {
    private final FindByIndexNameSessionRepository<?> sessions;
    private final AccountService accounts;

    public SessionRevocation(FindByIndexNameSessionRepository<?> sessions, AccountService accounts) {
        this.sessions = sessions;
        this.accounts = accounts;
    }

    public void revokeFor(UUID accountId) {
        String username = accounts.find(accountId).getUsername();
        sessions.findByPrincipalName(username).keySet().forEach(sessions::deleteById);
    }
}
