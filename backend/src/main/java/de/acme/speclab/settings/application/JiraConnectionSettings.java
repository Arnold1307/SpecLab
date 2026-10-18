package de.acme.speclab.settings.application;

import de.acme.speclab.integration.JiraConnectionUpdater;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Effective Jira connection: a stored override wins over the environment. Applied before it is saved. */
@Component
public class JiraConnectionSettings {

    private static final Logger log = LoggerFactory.getLogger(JiraConnectionSettings.class);

    private final SettingsService settings;
    private final JiraConnectionUpdater updater;
    private final String envBaseUrl;
    private final String envEmail;
    private final String envApiToken;
    private final String envProjectKey;

    JiraConnectionSettings(SettingsService settings, JiraConnectionUpdater updater,
                           @Value("${speclab.jira.base-url:}") String envBaseUrl,
                           @Value("${speclab.jira.email:}") String envEmail,
                           @Value("${speclab.jira.api-token:}") String envApiToken,
                           @Value("${speclab.jira.project-key:}") String envProjectKey) {
        this.settings = settings;
        this.updater = updater;
        this.envBaseUrl = envBaseUrl;
        this.envEmail = envEmail;
        this.envApiToken = envApiToken;
        this.envProjectKey = envProjectKey;
    }

    /** Applies the connection as it would be with {@code candidate} stored for {@code changedKey} (null: nothing changes). */
    public void applyWith(String changedKey, String candidate) {
        updater.apply(
            pick("jira.base-url", changedKey, candidate, envBaseUrl),
            pick("jira.email", changedKey, candidate, envEmail),
            pick("jira.api-token", changedKey, candidate, envApiToken),
            pick("jira.project-key", changedKey, candidate, envProjectKey));
    }

    /** Restores stored Jira overrides after startup; a failure is logged and the environment connection stays. */
    @EventListener(ApplicationReadyEvent.class)
    void applyStoredOverrides() {
        boolean stored = settings.value("jira.base-url").isPresent() || settings.value("jira.email").isPresent()
            || settings.value("jira.api-token").isPresent() || settings.value("jira.project-key").isPresent();
        if (!stored) return;
        try {
            applyWith(null, null);
        } catch (RuntimeException e) {
            log.warn("Gespeicherte Jira-Einstellungen konnten nicht angewendet werden, Umgebungswerte bleiben aktiv: {}", e.getMessage());
        }
    }

    private String pick(String settingKey, String changedKey, String candidate, String fallback) {
        String value = settingKey.equals(changedKey) ? candidate : settings.value(settingKey).orElse(null);
        return value == null || value.isBlank() ? fallback : value;
    }
}
