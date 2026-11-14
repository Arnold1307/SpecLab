package de.acme.speclab.spec.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties({PontixFactorySpecValidatorProperties.class, ActorHandoffProperties.class})
class FactorySpecValidatorConfig {

    /** The local structural checker is the default; deployments can use Pontix as the authoritative validator. */
    @Bean
    @ConditionalOnProperty(prefix = "speclab.pontix.factory-spec-validator", name = "enabled", havingValue = "false", matchIfMissing = true)
    FactorySpecValidator factorySpecValidator() {
        return new StructuralFactorySpecValidator();
    }

    @Bean
    @ConditionalOnProperty(prefix = "speclab.pontix.factory-spec-validator", name = "enabled", havingValue = "true")
    FactorySpecValidator pontixFactorySpecValidator(PontixFactorySpecValidatorProperties properties) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.timeout()).build());
        requestFactory.setReadTimeout(properties.timeout());
        return new PontixFactorySpecValidator(properties, RestClient.builder().requestFactory(requestFactory));
    }
}
