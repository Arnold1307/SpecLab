package de.acme.speclab.settings.application;

import de.acme.speclab.ai.AiConnectionUpdater;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Effective AI connection: a stored override wins over the environment default. A change is applied before it is
 * saved, so a connection that cannot be built is never stored.
 */
@Component
public class AiConnectionSettings {

    private static final Logger log = LoggerFactory.getLogger(AiConnectionSettings.class);

    private final SettingsService settings;
    private final AiConnectionUpdater updater;
    private final String envBaseUrl;
    private final String envApiKey;
    private final String envModel;

    AiConnectionSettings(SettingsService settings, AiConnectionUpdater updater,
                         @Value("${spring.ai.anthropic.base-url:https://api.anthropic.com}") String envBaseUrl,
                         @Value("${speclab.ai.api-key-present:}") String envApiKey,
                         @Value("${spring.ai.anthropic.chat.options.model}") String envModel) {
        this.settings = settings;
        this.updater = updater;
        this.envBaseUrl = envBaseUrl;
        this.envApiKey = envApiKey;
        this.envModel = envModel;
    }

    /** Applies the connection as it would be with {@code candidate} stored for {@code changedKey} (null: nothing changes). */
    public void applyWith(String changedKey, String candidate) {
        String baseUrl = pick("ai.base-url", changedKey, candidate, envBaseUrl);
        String apiKey = pick("ai.api-key", changedKey, candidate, envApiKey);
        String model = pick("ai.model", changedKey, candidate, envModel);
        updater.apply(baseUrl, apiKey, model);
    }

    /** Restores stored AI overrides after startup; a failure is logged, the environment connection stays active. */
    @EventListener(ApplicationReadyEvent.class)
    void applyStoredOverrides() {
        boolean stored = settings.value("ai.base-url").isPresent() || settings.value("ai.api-key").isPresent()
            || settings.value("ai.model").isPresent();
        if (!stored) return;
        try {
            applyWith(null, null);
        } catch (RuntimeException e) {
            log.warn("Gespeicherte KI-Einstellungen konnten nicht angewendet werden, Umgebungswerte bleiben aktiv: {}", e.getMessage());
        }
    }

    private String pick(String settingKey, String changedKey, String candidate, String fallback) {
        String value = settingKey.equals(changedKey) ? candidate : settings.value(settingKey).orElse(null);
        if (value == null || value.isBlank() || "missing".equalsIgnoreCase(value)) return fallback;
        return value;
    }
}
