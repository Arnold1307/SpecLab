package de.acme.speclab.retention.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("speclab.retention")
public class RetentionProperties {
    private int promptDays = 90;
    private int pseudonymizationDays = 90;
    private boolean pseudonymizationEnabled = true;

    public int getPromptDays() { return promptDays; }
    public void setPromptDays(int days) { validate(days); promptDays = days; }
    public int getPseudonymizationDays() { return pseudonymizationDays; }
    public void setPseudonymizationDays(int days) { validate(days); pseudonymizationDays = days; }
    public boolean isPseudonymizationEnabled() { return pseudonymizationEnabled; }
    public void setPseudonymizationEnabled(boolean enabled) { pseudonymizationEnabled = enabled; }
    static void validate(int days) {
        if (days < 1) throw new IllegalArgumentException("Retention days must be at least 1");
    }
}
