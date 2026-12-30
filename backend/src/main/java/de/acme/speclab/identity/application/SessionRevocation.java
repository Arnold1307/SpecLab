package de.acme.speclab.identity.application;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;
import java.util.Set;
import java.util.UUID;

/**
 * Ends sessions of an account. Spring Session indexes sessions by principal name, which is the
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
        sessionIdsOf(accountId).forEach(sessions::deleteById);
    }

    /** Ends every session of the account except {@code currentSessionId} (used after a password change). */
    public void revokeOthersFor(UUID accountId, String currentSessionId) {
        sessionIdsOf(accountId).stream()
            .filter(id -> !id.equals(currentSessionId))
            .forEach(sessions::deleteById);
    }

    private Set<String> sessionIdsOf(UUID accountId) {
        String username = accounts.find(accountId).getUsername();
        return sessions.findByPrincipalName(username).keySet();
    }
}
