package de.acme.speclab.shared;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Der API-Token-Client, der gerade einen Spec-Export liest. Liegt in shared, damit spec ohne Modulzyklus darauf zugreift. */
public record ApiClientContext(UUID tokenId, UUID projectId, String creatorPersonaId) {

    private static final String EXPORT_AUTHORITY = "SCOPE_spec:export";

    /** Leer, wenn der Aufruf nicht über ein API-Token mit Scope spec:export kommt. */
    public static Optional<ApiClientContext> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof ApiClientPrincipal principal)) {
            return Optional.empty();
        }
        boolean exportScope = auth.getAuthorities().stream().anyMatch(a -> EXPORT_AUTHORITY.equals(a.getAuthority()));
        if (!exportScope) {
            return Optional.empty();
        }
        return Optional.of(new ApiClientContext(principal.tokenId(), principal.projectId(), principal.creatorPersonaId()));
    }
}
