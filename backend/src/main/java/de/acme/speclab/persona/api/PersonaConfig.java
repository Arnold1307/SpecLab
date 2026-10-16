package de.acme.speclab.persona.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.web.context.annotation.RequestScope;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class PersonaConfig {

    @Bean
    @RequestScope(proxyMode = ScopedProxyMode.INTERFACES)
    CurrentPersona currentPersona() {
        PersonaView p = (PersonaView) ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                .getRequest().getAttribute(PersonaFilter.ATTR);
        return () -> p;
    }
}
