package de.acme.speclab.workshop;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.integration.infrastructure.LocalRepoAdapter;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.ai.ModelChoices;
import de.acme.speclab.ai.ModelRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

@DataJpaTest
@Import({TestcontainersConfig.class, AskTheCodeService.class, LocalRepoAdapter.class})
class AskTheCodeServiceTest {
    @Autowired AskTheCodeService askCode;
    @Autowired SpecVersionRepository specs;
    @Autowired PersonaRepository personas;
    @Autowired WorkItemRepository workItems;
    @MockitoBean LlmGateway llm;
    @MockitoBean ModelChoices choices;

    @BeforeEach
    void scriptedGateway() {
        when(llm.status()).thenReturn(new AiStatus("scripted", "skript", true, "Skript-Modus"));
        when(choices.selected(anyString(), any())).thenReturn(new ModelRef("anthropic", "claude-sonnet-5"));
    }

    @Test
    void scriptedModeReportsThatCodeContextIsUnavailable() {
        var dev = personas.findById("tom").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-980", "Payment Retry", "Test", "FEATURE", "HIGH", "payment-retry", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        var res = askCode.ask(spec.getId(), dev, "Wie funktioniert die Payment Retry-Logik?");

        assertThat(res.answer()).contains("Code- und Wiki-Kontext ist nicht verfuegbar");
        assertThat(res.sources()).hasSize(1).allSatisfy(source -> assertThat(source).startsWith("spec:"));
        assertThat(res.warnings()).anyMatch(w -> w.contains("keine Code- oder Wiki-Quellen"));
        assertThat(res.model()).isEqualTo("scripted");
    }

    @Test
    void answersAuthQuestionWithoutInventingCodeSources() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-981", "Auth Login", "Test", "FEATURE", "HIGH", "auth-login", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        var res = askCode.ask(spec.getId(), re, "Wie läuft das Login im AuthService?");

        assertThat(res.answer()).contains("Code- und Wiki-Kontext ist nicht verfuegbar");
        assertThat(res.sources()).hasSize(1).allSatisfy(source -> assertThat(source).startsWith("spec:"));
    }

    @Test
    void sendsTicketAndSpecContextToLlm() {
        when(llm.status()).thenReturn(new AiStatus("anthropic", "claude-sonnet-5", false, "Claude"));
        when(llm.complete(any(LlmRequest.class))).thenReturn("Die Retry-Logik liegt in Payment.");
        var dev = personas.findById("tom").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-982", "Payment Retry", "Test", "FEATURE", "HIGH", "payment-retry", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        var res = askCode.ask(spec.getId(), dev, "Wie funktioniert die Payment Retry-Logik?", "Ticket PROJ-982: Payment Retry");

        var captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(llm).complete(captor.capture());
        assertThat(captor.getValue().user()).contains("<kontext>").contains("Ticket PROJ-982: Payment Retry")
                .contains("keine Code- oder Wiki-Quellen");
        assertThat(res.answer()).startsWith("Die Retry-Logik liegt in Payment.");
    }
}
