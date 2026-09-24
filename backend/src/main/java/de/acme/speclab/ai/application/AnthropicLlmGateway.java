package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

public class AnthropicLlmGateway implements LlmBackend {
    private final ChatClient client;
    private final String model;

    public AnthropicLlmGateway(ChatClient.Builder builder, String model) {
        this.client = builder.build();
        this.model = model;
    }

    @Override
    public <T> LlmResult<T> structured(LlmRequest r, Class<T> type) {
        var entity = client.prompt().system(r.system()).user(r.user()).call().responseEntity(type);
        return new LlmResult<>(entity.entity(), in(entity.response()), out(entity.response()));
    }

    @Override
    public LlmResult<String> complete(LlmRequest r) {
        ChatResponse resp = client.prompt().system(r.system()).user(r.user()).call().chatResponse();
        return new LlmResult<>(resp.getResult().getOutput().getText(), in(resp), out(resp));
    }

    private static Integer in(ChatResponse r) {
        Usage u = r == null ? null : r.getMetadata().getUsage();
        return u == null ? null : u.getPromptTokens();
    }
    private static Integer out(ChatResponse r) {
        Usage u = r == null ? null : r.getMetadata().getUsage();
        return u == null ? null : u.getCompletionTokens();
    }

    @Override public String provider() { return "anthropic"; }
    @Override public String model() { return model; }
}
