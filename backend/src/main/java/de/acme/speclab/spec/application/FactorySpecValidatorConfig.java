package de.acme.speclab.spec.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class FactorySpecValidatorConfig {

    /** Ersetzt durch die echte Validator-Anbindung, sobald Design-Frage 1 beantwortet ist. */
    @Bean
    FactorySpecValidator factorySpecValidator() {
        return new UnconfiguredFactorySpecValidator();
    }
}
