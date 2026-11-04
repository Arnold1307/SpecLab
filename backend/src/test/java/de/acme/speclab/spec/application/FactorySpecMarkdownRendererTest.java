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

    private static FactorySpecDocument document(List<FactorySpecDocument.Requirement> requirements,
                                                List<FactorySpecDocument.PlanItem> ticketPlan) {
        return new FactorySpecDocument(
                FactorySpecDocument.FORMAT,
                "PAY",
                "Zahlung",
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                1,
                "APPROVED",
                "warum",
                "Zahlung soll erfasst werden",
                "design",
                List.of(),
                requirements,
                List.of(),
                List.of(),
                ticketPlan);
    }
}
