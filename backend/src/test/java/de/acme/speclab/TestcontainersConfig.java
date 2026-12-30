package de.acme.speclab;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.application.AuditingLlmGateway;
import de.acme.speclab.ai.application.ScriptedLlmGateway;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine");
    }

    // Tests never call the real model: the scripted gateway takes over from the production gateway.
    @Bean
    @Primary
    LlmGateway scriptedTestLlmGateway(LlmCallRepository calls) {
        return new AuditingLlmGateway(new ScriptedLlmGateway(), calls);
    }
}
