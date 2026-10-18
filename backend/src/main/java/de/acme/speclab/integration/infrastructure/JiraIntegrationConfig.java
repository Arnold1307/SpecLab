package de.acme.speclab.integration.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JiraProperties.class)
class JiraIntegrationConfig {

    @Bean
    @ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "true")
    JiraClient jiraClient(JiraProperties props, RestClient.Builder builder) {
        return new JiraClient(props, builder);
    }
}
