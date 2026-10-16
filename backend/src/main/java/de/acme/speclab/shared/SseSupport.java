package de.acme.speclab.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/** Führt KI-Arbeit im Hintergrund aus und meldet Status, Ergebnis oder Fehler als SSE. */
@Component
public class SseSupport {
    private static final Logger log = LoggerFactory.getLogger(SseSupport.class);
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public SseEmitter run(Function<Consumer<String>, Object> work) {
        SseEmitter emitter = new SseEmitter(150_000L);
        executor.submit(() -> {
            try {
                Object result = work.apply(text -> send(emitter, "status", Map.of("text", text)));
                send(emitter, "message", result);
                emitter.complete();
            } catch (DomainRuleViolation e) {
                error(emitter, 409, "Aktion nicht möglich", e.getMessage());
            } catch (NotFoundException e) {
                error(emitter, 404, "Nicht gefunden", e.getMessage());
            } catch (AiUnavailableException e) {
                error(emitter, 503, "KI nicht erreichbar", e.getMessage());
            } catch (RuntimeException e) {
                log.error("Fehler im SSE-Stream", e);
                error(emitter, 500, "Unerwarteter Fehler", "Etwas ist schiefgelaufen. Bitte erneut versuchen.");
            }
        });
        return emitter;
    }

    private static void error(SseEmitter emitter, int status, String title, String detail) {
        send(emitter, "error", Map.of("status", status, "title", title, "detail", detail));
        emitter.complete();
    }

    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            // Client hat die Verbindung geschlossen – der Serverzustand ist bereits gespeichert.
        }
    }
}
