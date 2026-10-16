package de.acme.speclab.spec;

import de.acme.speclab.integration.RepoFile;
import de.acme.speclab.spec.application.OpenSpecRenderer;
import de.acme.speclab.spec.application.SpecView;
import de.acme.speclab.spec.application.SpecView.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class OpenSpecRendererTest {
    final OpenSpecRenderer renderer = new OpenSpecRenderer();

    static SpecView spec(String reqTitle, String reqText, String scenTitle, String given) {
        var sc = new ScenarioView(UUID.randomUUID(), scenTitle, given, "der Kunde bestellt", "keine zweite Zahlung", "GENERATED", List.of());
        var r1 = new RequirementView(UUID.randomUUID(), "payment", reqTitle, reqText, List.of(sc));
        var r2 = new RequirementView(UUID.randomUUID(), "Notification Service!", "Mail", "Das System MUST eine Mail senden.", List.of(sc));
        return new SpecView(UUID.randomUUID(), "PROJ-347", 1, "DRAFT", "Warum\n# kein Titel", "Was", "- Ansatz",
                false, false, null, null, List.of(r1, r2),
                List.of(new TaskView(UUID.randomUUID(), 1, "Layer bauen", false)), List.of(), List.of());
    }

    @Test
    void rendersOpenSpecStructure() {
        List<RepoFile> files = renderer.render(spec("Retry", "Das System SHALL wiederholen.", "Doppelbestellung", "ein Retry läuft"), "add-payment-retry");
        assertThat(files).extracting(RepoFile::path).containsExactly(
            "openspec/changes/add-payment-retry/proposal.md",
            "openspec/changes/add-payment-retry/design.md",
            "openspec/changes/add-payment-retry/tasks.md",
            "openspec/changes/add-payment-retry/specs/payment/spec.md",
            "openspec/changes/add-payment-retry/specs/notification-service/spec.md");
        String spec = files.get(3).content();
        assertThat(spec).contains("## ADDED Requirements\n")
                .contains("### Requirement: Retry\nDas System SHALL wiederholen.")
                .contains("#### Scenario: Doppelbestellung\n- **GIVEN** ein Retry läuft\n- **WHEN** der Kunde bestellt\n- **THEN** keine zweite Zahlung");
        assertThat(files.get(0).content()).startsWith("## Why\n").contains("## What Changes\n");
        assertThat(files.get(2).content()).contains("- [ ] 1.1 Layer bauen");
    }

    @Test
    void addsShallWhenMissingAndKeepsSpecialCharactersSafe() {
        List<RepoFile> files = renderer.render(spec("Größe\n„groß“ #1", "Zahlungen *werden* wiederholt", "Zeile1\nZeile2", "`code` # x\nweiter"), "x");
        String spec = files.get(3).content();
        assertThat(spec).contains("### Requirement: Größe „groß“ #1\nDas System SHALL: Zahlungen *werden* wiederholt");
        assertThat(spec).contains("#### Scenario: Zeile1 Zeile2\n- **GIVEN** `code` # x weiter");
        assertThat(files.get(0).content()).contains("\\# kein Titel");
        assertThat(spec.lines().filter(l -> l.startsWith("#"))).allMatch(l -> l.startsWith("## ") || l.startsWith("### Requirement: ") || l.startsWith("#### Scenario: "));
    }
}
