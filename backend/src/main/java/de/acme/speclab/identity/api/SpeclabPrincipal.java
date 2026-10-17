package de.acme.speclab.identity.api;

import de.acme.speclab.persona.PersonaPrincipal;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * Principal of an authenticated session. Serializable because Spring Session JDBC persists it.
 * Implements {@link Principal} so {@code Authentication.getName()} (stored as the session's
 * PRINCIPAL_NAME, varchar(100)) is the username, not the record's {@code toString()}.
 * Implements {@link PersonaPrincipal} so the persona module resolves {@code CurrentPersona} from it.
 */
public record SpeclabPrincipal(UUID accountId, String username, String personaId, boolean admin)
        implements Principal, PersonaPrincipal, Serializable {

    @Override
    public String getName() {
        return username;
    }
}
