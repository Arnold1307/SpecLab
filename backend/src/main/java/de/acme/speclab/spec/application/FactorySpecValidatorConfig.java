package de.acme.speclab.spec.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class FactorySpecValidatorConfig {

    /**
     * Die Strukturprüfung folgt den aktuellen Pontix- und Flightdeck-v1-Regeln. Ein gemeinsames Validator-Artefakt
     * kann später dieses Bean ersetzen, ohne den Exportpfad zu ändern.
     */
    @Bean
    FactorySpecValidator factorySpecValidator() {
        return new StructuralFactorySpecValidator();
    }
}
