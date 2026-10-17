package de.acme.speclab.identity.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Interim: Spring Security would otherwise lock down every endpoint (401/403) as soon as the
 * starter is on the classpath. Keeps the Stufe-2 behaviour (header-based persona, no login) until
 * the real authentication chain replaces this class in a later Phase-A task.
 */
@Configuration(proxyBeanMethods = false)
public class InterimSecurityConfig {
    @Bean
    SecurityFilterChain interimFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a.anyRequest().permitAll())
            .csrf(c -> c.disable())
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .cors(Customizer.withDefaults());
        return http.build();
    }
}
