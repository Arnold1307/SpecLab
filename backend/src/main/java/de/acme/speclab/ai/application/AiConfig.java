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

@Configuration
class AiConfig {
    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    LlmGateway llmGateway(@Value("${speclab.ai.provider}") String provider,
                          @Value("${speclab.ai.api-key-present:}") String apiKey,
                          @Value("${spring.ai.anthropic.chat.options.model}") String model,
                          ObjectProvider<ChatClient.Builder> chatClient,
                          LlmCallRepository calls) {
        LlmBackend backend;
        if ("anthropic".equals(provider) && !apiKey.isBlank() && chatClient.getIfAvailable() != null) {
            backend = new AnthropicLlmGateway(chatClient.getObject(), model);
        } else {
            log.warn("SpecLab läuft im Skript-Modus (provider={}, API-Key vorhanden={})", provider, !apiKey.isBlank());
            backend = new ScriptedLlmGateway();
        }
        return new AuditingLlmGateway(backend, calls);
    }
}
