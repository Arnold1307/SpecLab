package de.acme.speclab.workflow.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Hourly timeout check (spec 8.2). Scheduling is enabled application-wide on SpeclabApplication (house
// pattern, like @EnableAsync). This bean only exists while workflow.enabled=true, so the job is off by default.
@Component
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
