package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FactorySpecMarkdownRendererTest {

    private final FactorySpecMarkdownRenderer renderer = new FactorySpecMarkdownRenderer();

    @Test
    @DisplayName("Ticket-Plan-Snapshot rendert Heading, Aktion und Importer-Hinweis")
    void ticketPlanSnapshotRendersPlanItem() {
        FactorySpecDocument.Scenario scenario = new FactorySpecDocument.Scenario(
                "AK-1", "Karte", "Karte liegt vor", "Betrag wird erfasst", "Zahlung ist gespeichert");
        FactorySpecDocument.Requirement requirement = new FactorySpecDocument.Requirement(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                "Zahlung",
                "Eine Kartenzahlung wird erfasst.",
                List.of(),
                List.of(),
                List.of(scenario));
        FactorySpecDocument.PlanItem planItem = new FactorySpecDocument.PlanItem(
                "PAY-1", "Zahlung erfassen", List.of("Karte"), List.of(), "anlegen", "");
        FactorySpecDocument document = document(List.of(requirement), List.of(planItem));

        String markdown = renderer.render(document);

        assertThat(markdown).contains(
                "### Ticket-Plan (SpecLab-Snapshot)",
                "#### Zahlung erfassen",
                "- Requirement-Key: PAY-1",
                "- Aktion: anlegen",
                "Der factory-spec/v1-Importer übernimmt diesen Hintergrundabschnitt nicht in seine Spec-Daten.",
                "## Ziel",
                "### AK-1");
    }

    @Test
    @DisplayName("Leerer Ticket-Plan nennt die fehlende Verfügbarkeit ohne Item-Überschriften")
    void emptyTicketPlanRendersUnavailableSentence() {
        FactorySpecDocument document = document(List.of(), List.of());

        String markdown = renderer.render(document);

        assertThat(markdown).contains("Kein Ticket-Plan für diese Version verfügbar.");
        assertThat(markdown).doesNotContain("####");
    }

    @Test
    @DisplayName("Checksumme ist stabil, steht vor dem schließenden Frontmatter und folgt dem Ziel")
    void checksumIsStableAndChangesWithGoal() {
        FactorySpecDocument document = document(List.of(), List.of());

        String first = renderer.render(document);
        String second = renderer.render(document);

        assertThat(checksumLine(first)).matches("^checksum: sha256:[a-f0-9]{64}$");
        assertThat(first.lines().filter(line -> line.startsWith("checksum:")).toList()).hasSize(1);
        assertThat(lineAfterChecksum(first)).isEqualTo("---");
        assertThat(second).isEqualTo(first);

        String otherGoal = renderer.render(document("Zahlung", "Ein anderes Ziel", List.of(), List.of()));
        assertThat(checksumLine(otherGoal)).matches("^checksum: sha256:[a-f0-9]{64}$");
        assertThat(checksumLine(otherGoal)).isNotEqualTo(checksumLine(first));

        String otherTitle = renderer.render(document("Andere Überschrift", "Zahlung soll erfasst werden", List.of(), List.of()));
        assertThat(checksumLine(otherTitle)).isEqualTo(checksumLine(first));

        FactorySpecDocument.PlanItem planItem = new FactorySpecDocument.PlanItem(
                "PAY-1", "Zahlung erfassen", List.of("Karte"), List.of(), "anlegen", "");
        String withPlan = renderer.render(document(List.of(), List.of(planItem)));
        assertThat(checksumLine(withPlan)).isNotEqualTo(checksumLine(first));

        FactorySpecDocument.PlanItem renamed = new FactorySpecDocument.PlanItem(
                "PAY-1", "Zahlung stornieren", List.of("Karte"), List.of(), "anlegen", "");
        String renamedPlan = renderer.render(document(List.of(), List.of(renamed)));
        assertThat(checksumLine(renamedPlan)).isNotEqualTo(checksumLine(withPlan));
    }

    private static String checksumLine(String markdown) {
        return markdown.lines().filter(line -> line.startsWith("checksum:")).findFirst().orElse("");
    }

    private static String lineAfterChecksum(String markdown) {
        String[] lines = markdown.split("\n", -1);
        for (int i = 0; i < lines.length - 1; i++) {
            if (lines[i].startsWith("checksum:")) {
                return lines[i + 1];
            }
        }
        return "";
    }

    private static FactorySpecDocument document(List<FactorySpecDocument.Requirement> requirements,
                                                List<FactorySpecDocument.PlanItem> ticketPlan) {
        return document("Zahlung", "Zahlung soll erfasst werden", requirements, ticketPlan);
    }

    private static FactorySpecDocument document(String title, String what,
                                                List<FactorySpecDocument.Requirement> requirements,
                                                List<FactorySpecDocument.PlanItem> ticketPlan) {
        return new FactorySpecDocument(
                FactorySpecDocument.FORMAT,
                "PAY",
                title,
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                1,
                "APPROVED",
                "warum",
                what,
                "design",
                List.of(),
                requirements,
                List.of(),
                List.of(),
                ticketPlan);
    }
}
