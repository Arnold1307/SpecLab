package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import java.util.Arrays;

@Configuration
class AiConfig {
    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);
    private static final String DEMO = "demo";
    private static final String MISSING_KEY = "missing";

    @Bean
    SwitchableLlmBackend switchableLlmBackend(@Value("${speclab.ai.provider}") String provider,
                          @Value("${speclab.ai.api-key-present:}") String apiKey,
                          @Value("${spring.ai.anthropic.chat.options.model}") String model,
                          Environment env,
                          ObjectProvider<ChatClient.Builder> chatClient) {
        boolean demo = Arrays.asList(env.getActiveProfiles()).contains(DEMO);
        boolean keyPresent = !apiKey.isBlank() && !MISSING_KEY.equalsIgnoreCase(apiKey);
        LlmBackend backend;

        if (!demo) {
            // Production: no scripted answers and no silent fallback. Misconfiguration stops startup.
            if ("scripted".equalsIgnoreCase(provider)) {
                throw new IllegalStateException("Der AI-Provider 'scripted' ist nur im Profil 'demo' erlaubt. Für den Produktionsbetrieb muss 'anthropic' mit einem gültigen ANTHROPIC_API_KEY konfiguriert werden.");
            }
            if (!"anthropic".equalsIgnoreCase(provider)) {
                throw new IllegalStateException("Unbekannter AI-Provider '" + provider + "'. Erlaubt im Produktionsbetrieb: 'anthropic'.");
            }
            if (!keyPresent) {
                throw new IllegalStateException("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
            }
            ChatClient.Builder builder = chatClient.getIfAvailable();
            if (builder == null) {
                throw new IllegalStateException("Anthropic-ChatClient ist nicht verfügbar, obwohl ein ANTHROPIC_API_KEY gesetzt ist.");
            }
            backend = new AnthropicLlmGateway(builder, model);
        } else if ("anthropic".equalsIgnoreCase(provider) && keyPresent && chatClient.getIfAvailable() != null) {
            backend = new AnthropicLlmGateway(chatClient.getObject(), model);
        } else {
            if ("anthropic".equalsIgnoreCase(provider)) {
                log.warn("Demo-Profil ohne gültigen ANTHROPIC_API_KEY: Skript-Modus wird verwendet");
            }
            backend = new ScriptedLlmGateway();
        }
        return new SwitchableLlmBackend(backend);
    }

    @Bean
    LlmGateway llmGateway(SwitchableLlmBackend backend, LlmCallRepository calls) {
        return new AuditingLlmGateway(backend, calls);
    }
}
