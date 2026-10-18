package de.acme.speclab.ai.application;

import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.ai.domain.LlmCall;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import de.acme.speclab.shared.AiUnavailableException;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class AuditingLlmGateway implements LlmGateway, AutoCloseable {
    static final String FRIENDLY = "Der KI-Partner antwortet gerade nicht. Deine Antworten sind gespeichert.";
    private final LlmBackend backend;
    private final LlmCallRepository calls;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AuditingLlmGateway(LlmBackend backend, LlmCallRepository calls) {
        this.backend = backend;
        this.calls = calls;
    }

    @Override
    public String complete(LlmRequest r) {
        return run(r, () -> backend.complete(r));
    }

    @Override
    public <T> T structured(LlmRequest r, Class<T> type) {
        return run(r, () -> backend.structured(r, type));
    }

    @Override
    public AiStatus status() {
        boolean scripted = "scripted".equals(backend.provider());
        String description = scripted
            ? "Skript-Modus: vorgefertigte Antworten, keine KI-Aufrufe"
            : "Anthropic " + backend.model();
        return new AiStatus(backend.provider(), backend.model(), scripted, description);
    }

    @Override
    public void close() {
        executor.close();
    }

    private <T> T run(LlmRequest r, Supplier<LlmResult<T>> call) {
        long start = System.nanoTime();
        Exception last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            Future<LlmResult<T>> f = executor.submit(call::get);
            try {
                LlmResult<T> result = f.get(r.timeout().toMillis(), TimeUnit.MILLISECONDS);
                audit(r, result.tokensIn(), result.tokensOut(), start, attempt == 0 ? "OK" : "RETRIED", result.value());
                return result.value();
            } catch (TimeoutException e) {
                f.cancel(true);
                last = e;
            } catch (ExecutionException e) {
                f.cancel(true);
                last = e.getCause() instanceof Exception ex ? ex : e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                last = e;
                break;
            }
        }
        audit(r, null, null, start, "ERROR", null);
        throw new AiUnavailableException(FRIENDLY, last);
    }

    private void audit(LlmRequest r, Integer in, Integer out, long start, String status, Object response) {
        int ms = (int) ((System.nanoTime() - start) / 1_000_000);
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        String prompt = json.writeValueAsString(java.util.Arrays.asList(r.system(), r.user()));
        String answer = response == null ? null : response instanceof String s ? s : json.writeValueAsString(response);
        calls.save(new LlmCall(r.workItemId(), r.personaId(), r.purpose().name(),
                backend.provider(), backend.model(), in, out, ms, status, prompt, answer));
    }
}
