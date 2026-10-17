package de.acme.speclab.identity.api;

import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * Principal of an authenticated session. Serializable because Spring Session JDBC persists it.
 * Implements {@link Principal} so {@code Authentication.getName()} (stored as the session's
 * PRINCIPAL_NAME, varchar(100)) is the username, not the record's {@code toString()}.
 */
public record SpeclabPrincipal(UUID accountId, String username, String personaId, boolean admin)
        implements Principal, Serializable {

    @Override
    public String getName() {
        return username;
    }
}
