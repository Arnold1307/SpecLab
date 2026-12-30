package de.acme.speclab.ai;

import de.acme.speclab.ai.application.AuditingLlmGateway;
import de.acme.speclab.ai.application.LlmBackend;
import de.acme.speclab.ai.application.LlmResult;
import de.acme.speclab.ai.domain.LlmCall;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import de.acme.speclab.shared.AiUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditingLlmGatewayTest {
    final LlmCallRepository calls = mock(LlmCallRepository.class);

    static LlmRequest req(Duration timeout) {
        return new LlmRequest(LlmPurpose.WORKSHOP_UNDERSTAND, "sys", "user", null, "lena", timeout, Map.of());
    }

    static LlmBackend backend(java.util.function.Supplier<String> answer) {
        return new LlmBackend() {
            public <T> LlmResult<T> structured(LlmRequest r, Class<T> type) { throw new UnsupportedOperationException(); }
            public LlmResult<String> complete(LlmRequest r) { return new LlmResult<>(answer.get(), 10, 20); }
            public String provider() { return "fake"; }
            public String model() { return "fake-1"; }
        };
    }

    @Test
    void successIsAuditedAsOk() {
        var gw = new AuditingLlmGateway(backend(() -> "hallo"), calls);
        assertThat(gw.complete(req(Duration.ofSeconds(1)))).isEqualTo("hallo");
        var captor = ArgumentCaptor.forClass(LlmCall.class);
        verify(calls).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("OK");
        assertThat(captor.getValue().getTokensOut()).isEqualTo(20);
        assertThat(captor.getValue().getPromptText()).isEqualTo("[\"sys\",\"user\"]");
        assertThat(captor.getValue().getResponseText()).isEqualTo("hallo");
    }

    @Test
    void oneFailureIsRetriedAndAuditedAsRetried() {
        AtomicInteger n = new AtomicInteger();
        var gw = new AuditingLlmGateway(backend(() -> {
            if (n.getAndIncrement() == 0) throw new IllegalStateException("kaputt");
            return "ok";
        }), calls);
        assertThat(gw.complete(req(Duration.ofSeconds(1)))).isEqualTo("ok");
        var captor = ArgumentCaptor.forClass(LlmCall.class);
        verify(calls).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("RETRIED");
    }

    @Test
    void timeoutTwiceBecomesFriendlyError() {
        var gw = new AuditingLlmGateway(backend(() -> {
            try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "zu spät";
        }), calls);
        assertThatThrownBy(() -> gw.complete(req(Duration.ofMillis(50))))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessage("Der KI-Partner antwortet gerade nicht. Deine Antworten sind gespeichert.");
        var captor = ArgumentCaptor.forClass(LlmCall.class);
        verify(calls).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("ERROR");
    }

    @Test
    void executionExceptionUnpacksCause() {
        var cause = new IllegalArgumentException("unbekannter fehler");
        var gw = new AuditingLlmGateway(backend(() -> { throw cause; }), calls);
        assertThatThrownBy(() -> gw.complete(req(Duration.ofSeconds(1))))
                .isInstanceOf(AiUnavailableException.class)
                .hasCause(cause);
    }

    @Test
    void canBeClosedAsAutoCloseable() {
        var gw = new AuditingLlmGateway(backend(() -> "ok"), calls);
        assertThatNoException().isThrownBy(gw::close);
    }
}
