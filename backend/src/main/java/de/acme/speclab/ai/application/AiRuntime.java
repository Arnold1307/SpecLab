package de.acme.speclab.ai.application;

import de.acme.speclab.ai.AiConnectionUpdater;
import org.springframework.stereotype.Component;

/** Builds a new backend from settings values and swaps it in only when the build succeeds. */
@Component
public class AiRuntime implements AiConnectionUpdater {

    interface BackendFactory {
        LlmBackend create(String baseUrl, String apiKey, String model);
    }

    private final SwitchableLlmBackend active;
    private final BackendFactory factory;

    AiRuntime(SwitchableLlmBackend active, BackendFactory factory) {
        this.active = active;
        this.factory = factory;
    }

    @Override
    public void apply(String baseUrl, String apiKey, String model) {
        LlmBackend next;
        try {
            next = factory.create(baseUrl, apiKey, model);
        } catch (RuntimeException e) {
            throw new IllegalStateException("KI-Verbindung konnte nicht aufgebaut werden: " + e.getMessage(), e);
        }
        active.swap(next);
    }
}
