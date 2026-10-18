package de.acme.speclab.retention.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RetentionJob {
    private final RetentionService retention;
    private final RetentionProperties properties;

    public RetentionJob(RetentionService retention, RetentionProperties properties) {
        this.retention = retention;
        this.properties = properties;
    }

    @Scheduled(cron = "${speclab.retention.cron:0 0 3 * * *}", zone = "${speclab.retention.zone:UTC}")
    public void run() {
        retention.pruneOldLlmPrompts(properties.getPromptDays());
        retention.pseudonymizeDepartedPersonas();
    }
}
