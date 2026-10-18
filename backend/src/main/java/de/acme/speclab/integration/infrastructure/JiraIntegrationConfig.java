package de.acme.speclab.integration.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JiraProperties.class)
class JiraIntegrationConfig {

    // RestClient.builder() instead of an injected RestClient.Builder: the auto-configured builder is not
    // available in every context, and an enabled Jira link must start regardless.
    @Bean
    @ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "true")
    JiraClient jiraClient(JiraProperties props) {
        return new JiraClient(props, RestClient.builder());
    }
}
