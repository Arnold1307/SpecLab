package de.acme.speclab.ai.application;

import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.ai.ModelCatalog;
import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.ai.domain.LlmCall;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import de.acme.speclab.shared.AiUnavailableException;
import de.acme.speclab.shared.DomainRuleViolation;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class AuditingLlmGateway implements LlmGateway, AutoCloseable {
    static final String FRIENDLY = "Der KI-Partner antwortet gerade nicht. Deine Antworten sind gespeichert.";
    private final LlmBackend backend;
    private final LlmCallRepository calls;
    private final ModelCatalog catalog;
    private final de.acme.speclab.ai.ModelChoices choices;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AuditingLlmGateway(LlmBackend backend, LlmCallRepository calls) {
        this(backend, calls, null);
    }

    /** Mit Katalog werden nur freigegebene Modelle angenommen; ohne Katalog gilt jedes Modell. */
    public AuditingLlmGateway(LlmBackend backend, LlmCallRepository calls, ModelCatalog catalog) {
        this(backend, calls, catalog, null);
    }
    public AuditingLlmGateway(LlmBackend backend, LlmCallRepository calls, ModelCatalog catalog,
                              de.acme.speclab.ai.ModelChoices choices) {
        this.choices = choices;
        this.backend = backend;
        this.calls = calls;
        this.catalog = catalog;
    }

    @Override
    public String complete(LlmRequest r) {
        LlmRequest selected = resolve(r);
        return run(selected, () -> backend.complete(selected));
    }

    @Override
    public <T> T structured(LlmRequest r, Class<T> type) {
        LlmRequest selected = resolve(r);
        return run(selected, () -> backend.structured(selected, type));
    }

    private LlmRequest resolve(LlmRequest r) {
        if (choices != null) return choices.resolve(r);
        if (catalog != null && r.modelRef() != null) catalog.requireAllowed(r.modelRef(), r.purpose());
        return r;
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
        throw new AiUnavailableException(FRIENDLY + (r.modelRef() == null ? "" : " Modell: " + r.modelRef().provider() + " / " + r.modelRef().model() + "."), last);
    }

    private void audit(LlmRequest r, Integer in, Integer out, long start, String status, Object response) {
        int ms = (int) ((System.nanoTime() - start) / 1_000_000);
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        String prompt = json.writeValueAsString(java.util.Arrays.asList(r.system(), r.user()));
        String answer = response == null ? null : response instanceof String s ? s : json.writeValueAsString(response);
        ModelRef used = r.modelRef();
        String provider = used != null ? used.provider() : backend.provider();
        String model = used != null ? used.model() : backend.model();
        calls.save(new LlmCall(r.workItemId(), r.personaId(), r.purpose().name(),
                provider, model, in, out, ms, status, prompt, answer));
    }
}
