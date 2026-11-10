package de.acme.speclab.ai.application;

import de.acme.speclab.ai.ModelChoices;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

// Package-private AiConfig is only reachable from this package.
class AiConfigFailFastTest {

    private static ApplicationContextRunner runner(String provider, String apiKey, String... profiles) {
        ApplicationContextRunner base = new ApplicationContextRunner()
            .withUserConfiguration(AiConfig.class)
            .withBean(LlmCallRepository.class, () -> Mockito.mock(LlmCallRepository.class))
            .withBean(ModelChoices.class, () -> Mockito.mock(ModelChoices.class))
            .withPropertyValues(
                "speclab.ai.provider=" + provider,
                "speclab.ai.api-key-present=" + apiKey,
                "spring.ai.anthropic.chat.options.model=claude-sonnet-5",
                "speclab.ai.models[0].provider=anthropic",
                "speclab.ai.models[0].model=claude-sonnet-5",
                "speclab.ai.models[0].label=Claude Sonnet 5",
                "speclab.ai.models[0].capabilities[0]=text");
        if (profiles.length > 0) {
            return base.withPropertyValues("spring.profiles.active=" + String.join(",", profiles));
        }
        return base;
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
    void goldenPathProfileStartsWithoutApiKey() {
        runner("anthropic", "", "golden-path").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).hasSingleBean(SwitchableLlmBackend.class);
            assertThat(ctx.getBean(SwitchableLlmBackend.class).provider()).isEqualTo("scripted");
        });
    }

    @Test
    void goldenPathPlusProdFailsStartup() {
        runner("anthropic", "", "golden-path", "prod").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(rootCause(ctx.getStartupFailure()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(AiConfig.GOLDEN_PATH_PROD_REJECTED);
        });
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t;
    }
}
