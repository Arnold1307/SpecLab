package de.acme.speclab.identity;

import de.acme.speclab.identity.api.SpeclabPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * Test helper: authenticates a MockMvc request as the account linked to the given persona.
 * No real login (see AuthApiTest for that): sets a SpeclabPrincipal in the security context
 * and adds a valid CSRF token so state-changing requests pass the filter chain.
 * Usage: {@code mvc.perform(get("/api/...").with(AsPersona.as("lena")))}.
 */
public final class AsPersona {
    private AsPersona() {}

    public static RequestPostProcessor as(String personaId) {
        return as(personaId, "lena".equals(personaId));
    }

    public static RequestPostProcessor as(String personaId, boolean admin) {
        SpeclabPrincipal principal = new SpeclabPrincipal(
                UUID.nameUUIDFromBytes(("test-" + personaId).getBytes()), personaId, personaId, admin);
        var authorities = admin
                ? List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN"))
                : List.of(new SimpleGrantedAuthority("ROLE_USER"));
        var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        RequestPostProcessor authPp = authentication(auth);
        RequestPostProcessor csrfPp = csrf();
        return request -> csrfPp.postProcessRequest(authPp.postProcessRequest(request));
    }
}
