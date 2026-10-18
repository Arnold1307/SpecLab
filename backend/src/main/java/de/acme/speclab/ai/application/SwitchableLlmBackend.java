package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;

/** Delegates to the active backend; the active one can be replaced at runtime. */
class SwitchableLlmBackend implements LlmBackend {

    private volatile LlmBackend active;

    SwitchableLlmBackend(LlmBackend initial) {
        this.active = initial;
    }

    void swap(LlmBackend next) {
        this.active = next;
    }

    @Override
    public <T> LlmResult<T> structured(LlmRequest request, Class<T> type) {
        return active.structured(request, type);
    }

    @Override
    public LlmResult<String> complete(LlmRequest request) {
        return active.complete(request);
    }

    @Override
    public String provider() {
        return active.provider();
    }

    @Override
    public String model() {
        return active.model();
    }
}
