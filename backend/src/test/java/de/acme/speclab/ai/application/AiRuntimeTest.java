package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiRuntimeTest {

    private static LlmBackend backend(String model) {
        return new LlmBackend() {
            @Override public <T> LlmResult<T> structured(LlmRequest request, Class<T> type) { throw new UnsupportedOperationException(); }
            @Override public LlmResult<String> complete(LlmRequest request) { return new LlmResult<>("ok", 1, 1); }
            @Override public String provider() { return "anthropic"; }
            @Override public String model() { return model; }
        };
    }

    @Test
    void applyingNewSettingsSwitchesTheActiveBackend() {
        SwitchableLlmBackend active = new SwitchableLlmBackend(backend("old-model"));
        AiRuntime runtime = new AiRuntime(active, (url, key, model) -> backend(model));

        runtime.apply("https://example.test", "key", "new-model");

        assertThat(active.model()).isEqualTo("new-model");
    }

    @Test
    void aFailedRebuildKeepsTheWorkingBackend() {
        SwitchableLlmBackend active = new SwitchableLlmBackend(backend("old-model"));
        AiRuntime runtime = new AiRuntime(active, (url, key, model) -> {
            throw new IllegalArgumentException("ungültige Basis-URL");
        });

        assertThatThrownBy(() -> runtime.apply("not a url", "key", "new-model"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("ungültige Basis-URL");
        assertThat(active.model()).isEqualTo("old-model");
    }
}
