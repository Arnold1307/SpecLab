package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;

/** Intern: ein konkreter KI-Anbieter. Nach außen gibt es nur LlmGateway. */
public interface LlmBackend {
    <T> LlmResult<T> structured(LlmRequest request, Class<T> type);
    LlmResult<String> complete(LlmRequest request);
    String provider();
    String model();
}
