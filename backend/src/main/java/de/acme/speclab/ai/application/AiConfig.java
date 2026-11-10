package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.ModelCatalog;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration
@EnableConfigurationProperties(AiModelsProperties.class)
class AiConfig {
    private static final String MISSING_KEY = "missing";
    static final String GOLDEN_PATH_PROD_REJECTED =
            "Profil 'golden-path' darf nicht zusammen mit dem Produktionsprofil 'prod' aktiv sein.";

    // Golden Path: vorbereitete Antworten ohne API-Schlüssel.
    // Produktion: kein stiller Fallback – fehlender Schlüssel oder unbekannter Provider stoppt den Start.
    @Bean
    SwitchableLlmBackend switchableLlmBackend(Environment env,
                          @Value("${speclab.ai.provider}") String provider,
                          @Value("${speclab.ai.api-key-present:}") String apiKey,
                          @Value("${spring.ai.anthropic.chat.options.model}") String model,
                          ObjectProvider<ChatClient.Builder> chatClient) {
        boolean goldenPath = env.acceptsProfiles(Profiles.of("golden-path"));
        boolean prod = env.acceptsProfiles(Profiles.of("prod"));
        if (goldenPath && prod) {
            throw new IllegalStateException(GOLDEN_PATH_PROD_REJECTED);
        }
        if (goldenPath) {
            return new SwitchableLlmBackend(new ScriptedLlmGateway());
        }
        if (!"anthropic".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("Unbekannter AI-Provider '" + provider + "'. Erlaubt: 'anthropic'.");
        }
        boolean keyPresent = !apiKey.isBlank() && !MISSING_KEY.equalsIgnoreCase(apiKey);
        if (!keyPresent) {
            throw new IllegalStateException("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
        }
        ChatClient.Builder builder = chatClient.getIfAvailable();
        if (builder == null) {
            throw new IllegalStateException("Anthropic-ChatClient ist nicht verfügbar, obwohl ein ANTHROPIC_API_KEY gesetzt ist.");
        }
        return new SwitchableLlmBackend(new AnthropicLlmGateway(builder, model));
    }

    // Welle 1: der Katalog darf nur Modelle des angebundenen Anbieters enthalten.
    @Bean
    ModelCatalog modelCatalog(AiModelsProperties props) {
        ModelCatalog catalog = new ModelCatalog(props.models());
        catalog.all().forEach(e -> {
            if (!"anthropic".equalsIgnoreCase(e.provider())) {
                throw new IllegalStateException("KI-Modell '" + e.model() + "': Anbieter '" + e.provider()
                        + "' ist noch nicht angebunden. Erlaubt: 'anthropic'.");
            }
        });
        return catalog;
    }

    @Bean
    LlmGateway llmGateway(SwitchableLlmBackend backend, LlmCallRepository calls, ModelCatalog catalog, de.acme.speclab.ai.ModelChoices choices) {
        return new AuditingLlmGateway(backend, calls, catalog, choices);
    }
}
