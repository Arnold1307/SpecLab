package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AiConfig {
    private static final String MISSING_KEY = "missing";

    @Bean
    LlmGateway llmGateway(@Value("${speclab.ai.provider}") String provider,
                          @Value("${speclab.ai.api-key-present:}") String apiKey,
                          @Value("${spring.ai.anthropic.chat.options.model}") String model,
                          ObjectProvider<ChatClient.Builder> chatClient,
                          LlmCallRepository calls) {
        // No scripted answers and no silent fallback. Misconfiguration stops startup.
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
        return new AuditingLlmGateway(new AnthropicLlmGateway(builder, model), calls);
    }
}
