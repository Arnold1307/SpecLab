package de.acme.speclab.ai.application;

import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

// Package-private AiConfig is only reachable from this package.
class AiConfigFailFastTest {

    private static ApplicationContextRunner runner(String provider, String apiKey) {
        return new ApplicationContextRunner()
            .withUserConfiguration(AiConfig.class)
            .withBean(LlmCallRepository.class, () -> Mockito.mock(LlmCallRepository.class))
            .withPropertyValues(
                "speclab.ai.provider=" + provider,
                "speclab.ai.api-key-present=" + apiKey,
                "spring.ai.anthropic.chat.options.model=claude-sonnet-5");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "missing"})
    void anthropicWithoutValidKeyFailsStartup(String apiKey) {
        runner("anthropic", apiKey).run((AssertableApplicationContext ctx) -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure())
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
        });
    }

    @Test
    void scriptedProviderFailsStartup() {
        runner("scripted", "").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(rootCause(ctx.getStartupFailure()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unbekannter AI-Provider 'scripted'");
        });
    }

    @Test
    void gatewayWithoutConnectionSettingsFailsStartup() {
        new ApplicationContextRunner()
            .withUserConfiguration(AiConfig.class)
            .withBean(LlmCallRepository.class, () -> Mockito.mock(LlmCallRepository.class))
            .withPropertyValues(
                "speclab.ai.provider=gateway",
                "speclab.ai.api-key-present=",
                "speclab.ai.models[0].provider=gateway",
                "speclab.ai.models[0].model=gruendlich",
                "speclab.ai.models[0].label=Gateway gruendlich",
                "speclab.ai.models[0].capabilities[0]=text")
            .run(ctx -> {
                assertThat(ctx).hasFailed();
                assertThat(rootCause(ctx.getStartupFailure()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Basis-URL, Dienst-Token und Mandanten-ID");
            });
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t;
    }
}
