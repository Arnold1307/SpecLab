package de.acme.speclab.ai;

import de.acme.speclab.ai.application.ScriptedLlmGateway;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class ScriptedLlmGatewayTest {
    record Turn(Decision decision, String question, List<String> choices, List<String> sources, boolean readyForNextStep) {}
    record Decision(String topic, String text) {}
    record Spec(String why, String what, List<Requirement> requirements, String designMd, List<String> tasks) {}
    record Requirement(String capability, String title, String text, List<Scenario> scenarios) {}
    record Scenario(String title, String given, String when, String then, List<String> decisionTopics) {}

    final ScriptedLlmGateway scripted = new ScriptedLlmGateway();

    static LlmRequest req(String ticket, String step, int turn, String lastAnswer) {
        return new LlmRequest(LlmPurpose.WORKSHOP_UNDERSTAND, "", "", null, "lena", Duration.ofSeconds(5),
                Map.of("ticketKey", ticket, "step", step, "turnIndex", String.valueOf(turn), "lastAnswer", lastAnswer));
    }

    @Test
    void proj347FirstQuestionAsksForProviders() {
        Turn t = scripted.structured(req("PROJ-347", "UNDERSTAND", 0, ""), Turn.class).value();
        assertThat(t.question()).contains("Zahlungsanbieter");
        assertThat(t.decision()).isNull();
        assertThat(t.choices()).hasSizeBetween(2, 4);
    }

    @Test
    void laterTurnRecordsTheActualAnswerAsDecision() {
        Turn t = scripted.structured(req("PROJ-347", "UNDERSTAND", 1, "Nur Stripe"), Turn.class).value();
        assertThat(t.decision().text()).isEqualTo("Nur Stripe");
        assertThat(t.sources()).isEmpty();
    }

    @Test
    void unknownTicketUsesGenericScriptAndNeverRunsOut() {
        Turn t = scripted.structured(req("PROJ-999", "CHALLENGE", 42, "egal"), Turn.class).value();
        assertThat(t.question()).isNotBlank();
        assertThat(t.readyForNextStep()).isTrue();
    }

    @Test
    void negativeTurnIndexClampsToZeroAndUnknownStepFallsBackToUnderstand() {
        Turn t = scripted.structured(req("PROJ-347", "UNKNOWN_STEP", -5, ""), Turn.class).value();
        assertThat(t.question()).contains("Zahlungsanbieter");
        assertThat(t.decision()).isNull();
    }

    @Test
    void escapeHandlesBackslashQuotesAndSpecialWhitespace() {
        Turn t = scripted.structured(req("PROJ-347", "UNDERSTAND", 1, "Antwort mit \"Quotes\", \\Backslash, \r\nNewline und \tTab"), Turn.class).value();
        assertThat(t.decision().text()).isEqualTo("Antwort mit \"Quotes\", \\Backslash, \r\nNewline und \tTab");
    }

    @Test
    void proj347SpecGenerationDeserializesCorrectly() {
        var specReq = new LlmRequest(LlmPurpose.SPEC_GENERATE, "", "", null, "lena", Duration.ofSeconds(5),
                Map.of("ticketKey", "PROJ-347"));
        Spec s = scripted.structured(specReq, Spec.class).value();
        assertThat(s.why()).contains("Fehlgeschlagene Zahlungen");
        assertThat(s.what()).contains("Retry-Layer");
        assertThat(s.requirements()).isNotEmpty();
        assertThat(s.requirements().getFirst().capability()).isEqualTo("payment");
        assertThat(s.designMd()).contains("PaymentRetryLayer");
        assertThat(s.tasks()).contains("PaymentRetryLayer mit Exponential Backoff anlegen");
    }

    @Test
    void genericSpecGenerationDeserializesCorrectly() {
        var specReq = new LlmRequest(LlmPurpose.SPEC_GENERATE, "", "", null, "lena", Duration.ofSeconds(5),
                Map.of("ticketKey", "PROJ-999"));
        Spec s = scripted.structured(specReq, Spec.class).value();
        assertThat(s.why()).isNotBlank();
        assertThat(s.what()).isNotBlank();
        assertThat(s.requirements()).hasSize(1);
        assertThat(s.requirements().getFirst().capability()).isEqualTo("core");
        assertThat(s.tasks()).isNotEmpty();
    }

    @Test
    void promptTemplatesRendersWithVariables() {
        String rendered = PromptTemplates.render("challenge", Map.of("areasDone", "RANDFAELLE, FEHLERPFADE"));
        assertThat(rendered).contains("Du bist der KI-Sparringpartner in SpecLab im Schritt „Auf Herz & Nieren prüfen“.");
        assertThat(rendered).contains("Bereits geprüft: RANDFAELLE, FEHLERPFADE");
    }
}
