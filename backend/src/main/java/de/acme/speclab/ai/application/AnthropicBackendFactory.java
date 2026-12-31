package de.acme.speclab.ai.application;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Builds the production Anthropic-compatible backend from connection values (base URL, key, model). */
@Component
class AnthropicBackendFactory implements AiRuntime.BackendFactory {

    @Override
    public LlmBackend create(String baseUrl, String apiKey, String model) {
        AnthropicClient client = AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            .baseUrl(baseUrl)
            .build();
        AnthropicChatModel chatModel = AnthropicChatModel.builder()
            .anthropicClient(client)
            .options(AnthropicChatOptions.builder().model(model).maxTokens(4096).build())
            .build();
        return new AnthropicLlmGateway(ChatClient.builder(chatModel), model);
    }
}
