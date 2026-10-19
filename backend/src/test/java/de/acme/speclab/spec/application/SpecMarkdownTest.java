package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpecMarkdownTest {

    @Test
    void rendersHeadingReasonRequirementsAndScenarios() {
        var scenario = new SpecView.ScenarioView(UUID.randomUUID(), "Erneuter Versuch", "eine Zahlung scheitert",
                "der Dienst antwortet nicht", "es wird nach 5 Minuten erneut versucht", "manual", List.of("Retry"));
        var requirement = new SpecView.RequirementView(UUID.randomUUID(), "payment", "Zahlungswiederholung",
                "Das System SHALL Zahlungen wiederholen.", List.of(scenario));
        var spec = new SpecView(UUID.randomUUID(), "PROJ-347", 2, "APPROVED", "Zahlungen schlagen fehl",
                "Wiederholung eingeführt", "Queue", false, false, null, Instant.now(),
                List.of(requirement), List.of(), List.of(), List.of());

        String md = SpecMarkdown.render(spec);

        assertThat(md).startsWith("# PROJ-347 – Spec v2");
        assertThat(md).contains("## Warum\nZahlungen schlagen fehl");
        assertThat(md).contains("### Zahlungswiederholung\nDas System SHALL Zahlungen wiederholen.");
        assertThat(md).contains("- Szenario Erneuter Versuch: gegeben eine Zahlung scheitert, wenn der Dienst antwortet nicht, dann es wird nach 5 Minuten erneut versucht");
        assertThat(md).contains("## Ansatz\nQueue");
    }
}
