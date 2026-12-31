package de.acme.speclab.spec.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ActorHandoffProperties.class)
class FactorySpecValidatorConfig {

    /** The local structural checker validates every factory-spec/v1 export. */
    @Bean
    FactorySpecValidator factorySpecValidator() {
        return new StructuralFactorySpecValidator();
    }
}
