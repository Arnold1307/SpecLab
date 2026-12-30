package de.acme.speclab.workflow.application;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Clock for the workflow module. Tests replace it with a mock to drive timeouts (spec 8.2).
@Configuration(proxyBeanMethods = false)
public class WorkflowClockConfiguration {

    @Bean
    Clock workflowClock() {
        return Clock.systemUTC();
    }
}
