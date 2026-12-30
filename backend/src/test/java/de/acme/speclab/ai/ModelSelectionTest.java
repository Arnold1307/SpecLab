package de.acme.speclab.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import de.acme.speclab.ai.application.AuditingLlmGateway;
import de.acme.speclab.ai.application.LlmBackend;
import de.acme.speclab.ai.application.LlmResult;
import de.acme.speclab.ai.domain.LlmCall;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ModelSelectionTest {

    final LlmCallRepository calls = mock(LlmCallRepository.class);
    final ModelCatalog catalog = new ModelCatalog(List.of(
            new ModelCatalog.Entry("anthropic", "claude-sonnet-5", "Sonnet 5", List.of("structured_output")),
            new ModelCatalog.Entry("anthropic", "claude-haiku-5", "Haiku 5", List.of("structured_output"))));
    final AtomicReference<LlmRequest> seen = new AtomicReference<>();
    final LlmBackend backend = new LlmBackend() {
        public <T> LlmResult<T> structured(LlmRequest r, Class<T> type) { throw new UnsupportedOperationException(); }
        public LlmResult<String> complete(LlmRequest r) { seen.set(r); return new LlmResult<>("ok", 1, 2); }
        public String provider() { return "anthropic"; }
        public String model() { return "claude-sonnet-5"; }
    };

    static LlmRequest request(ModelRef ref) {
        return new LlmRequest(LlmPurpose.SPEC_GENERATE, "sys", "user", null, "lena",
                Duration.ofSeconds(1), Map.of(), ref);
    }

    @Test
    void firstEntryIsTheDefault() {
        assertThat(catalog.defaultRef()).isEqualTo(new ModelRef("anthropic", "claude-sonnet-5"));
        assertThat(catalog.allows(new ModelRef("anthropic", "claude-haiku-5"))).isTrue();
        assertThat(catalog.allows(new ModelRef("anthropic", "unbekannt"))).isFalse();
    }

    @Test
    void catalogWithoutModelsIsRejected() {
        assertThatThrownBy(() -> new ModelCatalog(List.of())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void catalogAcceptsCompanyMcpGatewayModels() {
        ModelCatalog gateway = new ModelCatalog(List.of(
                new ModelCatalog.Entry("gateway", "gruendlich", "Gateway gruendlich", List.of("text"))));

        assertThat(gateway.defaultRef()).isEqualTo(new ModelRef("gateway", "gruendlich"));
    }

    @Test
    void auditRecordsTheRequestedModel() {
        var gw = new AuditingLlmGateway(backend, calls, catalog);

        gw.complete(request(new ModelRef("anthropic", "claude-haiku-5")));

        assertThat(seen.get().modelRef()).isEqualTo(new ModelRef("anthropic", "claude-haiku-5"));
        var captor = ArgumentCaptor.forClass(LlmCall.class);
        verify(calls).save(captor.capture());
        assertThat(captor.getValue().getModel()).isEqualTo("claude-haiku-5");
        assertThat(captor.getValue().getProvider()).isEqualTo("anthropic");
    }

    @Test
    void unlistedModelIsRejectedBeforeAnyCall() {
        var gw = new AuditingLlmGateway(backend, calls, catalog);

        assertThatThrownBy(() -> gw.complete(request(new ModelRef("anthropic", "unbekannt"))))
                .isInstanceOf(DomainRuleViolation.class);
        assertThat(seen.get()).isNull();
        verify(calls, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void requestWithoutModelUsesBackendDefaultAndIsAudited() {
        var gw = new AuditingLlmGateway(backend, calls, catalog);

        gw.complete(request(null));

        var captor = ArgumentCaptor.forClass(LlmCall.class);
        verify(calls).save(captor.capture());
        assertThat(captor.getValue().getModel()).isEqualTo("claude-sonnet-5");
    }
}
