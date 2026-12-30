package de.acme.speclab.persona.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.annotation.RequestScope;

@Configuration
public class PersonaConfig {

    /**
     * Resolves the acting persona from the authenticated session principal. Request-scoped and read from
     * {@link SecurityContextHolder}, so it must only be used on the request thread.
     */
    @Bean
    @RequestScope(proxyMode = ScopedProxyMode.INTERFACES)
    CurrentPersona currentPersona(Personas personas) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof PersonaPrincipal principal)) {
            throw new IllegalStateException(
                    "CurrentPersona requires an authenticated session principal; is this route authenticated?");
        }
        PersonaView p = personas.find(principal.personaId()).orElseThrow(() -> new IllegalStateException(
                "Authenticated principal references unknown persona '" + principal.personaId() + "'"));
        return () -> p;
    }
}
