package de.acme.speclab.identity.api;

import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.shared.ApiClientPrincipal;
import java.io.Serializable;
import java.security.Principal;
import java.util.Set;
import java.util.UUID;

public record ApiTokenPrincipal(
        UUID tokenId,
        String tokenName,
        String creatorPersonaId,
        UUID projectId,
        Set<String> scopes
) implements Principal, PersonaPrincipal, ApiClientPrincipal, Serializable {

    @Override
    public String getName() {
        return "token:" + tokenName;
    }

    @Override
    public String personaId() {
        return creatorPersonaId;
    }

    public boolean hasScope(String scope) {
        return scopes != null && scopes.contains(scope);
    }

    @Override public boolean apiToken() { return true; }
    @Override public UUID tokenProjectId() { return projectId; }
    @Override public Set<String> tokenScopes() { return scopes == null ? Set.of() : scopes; }
}
