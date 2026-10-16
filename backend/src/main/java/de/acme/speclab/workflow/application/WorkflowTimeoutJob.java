package de.acme.speclab.workflow.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Hourly timeout check (spec 8.2). Scheduling is enabled here and not globally: the application had
// no @EnableScheduling, and this bean only exists while workflow.enabled=true.
@Component
@EnableScheduling
@ConditionalOnProperty(name = "workflow.enabled", havingValue = "true")
public class WorkflowTimeoutJob {

    private final WorkflowTimeoutService timeouts;

    public WorkflowTimeoutJob(WorkflowTimeoutService timeouts) {
        this.timeouts = timeouts;
    }

    @Scheduled(cron = "0 0 * * * *")
    public void tick() {
        timeouts.checkTimeouts();
    }
}
