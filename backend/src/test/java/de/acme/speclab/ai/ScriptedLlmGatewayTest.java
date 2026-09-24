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
}
