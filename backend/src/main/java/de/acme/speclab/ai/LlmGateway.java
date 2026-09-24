package de.acme.speclab.ai;

public interface LlmGateway {
    String complete(LlmRequest request);
    <T> T structured(LlmRequest request, Class<T> type);
    AiStatus status();
}
