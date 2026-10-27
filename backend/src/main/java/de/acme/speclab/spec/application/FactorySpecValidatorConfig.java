package de.acme.speclab.spec.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class FactorySpecValidatorConfig {

    /**
     * Standard ist die Strukturprüfung. Die Anbindung des Pontix-Validators ersetzt dieses Bean später, ohne dass
     * der Export geändert werden muss.
     */
    @Bean
    FactorySpecValidator factorySpecValidator() {
        return new StructuralFactorySpecValidator();
    }
}
