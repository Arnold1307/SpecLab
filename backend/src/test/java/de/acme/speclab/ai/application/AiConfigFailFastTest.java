package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

// Package-private AiConfig is only reachable from this package. Profiles are set explicitly:
// "demo" allows the scripted fallback, any other name stands for production.
class AiConfigFailFastTest {

    private static ApplicationContextRunner runner(String provider, String apiKey, String profile) {
        return new ApplicationContextRunner()
            .withUserConfiguration(AiConfig.class)
            .withBean(LlmCallRepository.class, () -> Mockito.mock(LlmCallRepository.class))
            .withPropertyValues(
                "speclab.ai.provider=" + provider,
                "speclab.ai.api-key-present=" + apiKey,
                "spring.ai.anthropic.chat.options.model=claude-sonnet-5")
            .withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles(profile));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "missing"})
    void productionAnthropicWithoutValidKeyFailsStartup(String apiKey) {
        runner("anthropic", apiKey, "prod").run((AssertableApplicationContext ctx) -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure())
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
        });
    }

    @Test
    void productionScriptedProviderFailsStartup() {
        runner("scripted", "", "prod").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure())
                .hasRootCauseInstanceOf(IllegalStateException.class);
            assertThat(rootCause(ctx.getStartupFailure()).getMessage())
                .contains("'scripted' ist nur im Profil 'demo' erlaubt");
        });
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t;
    }

    @Test
    void demoWithoutKeyFallsBackToLabelledScriptedGateway() {
        runner("anthropic", "", "demo").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            var status = ctx.getBean(LlmGateway.class).status();
            assertThat(status.provider()).isEqualTo("scripted");
            assertThat(status.scripted()).isTrue();
            assertThat(status.description()).contains("Skript-Modus");
        });
    }
}
