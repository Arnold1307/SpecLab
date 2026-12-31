package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FactorySpecMarkdownRendererTest {

    private final FactorySpecMarkdownRenderer renderer = new FactorySpecMarkdownRenderer();

    @Test
    @DisplayName("Ticket-Plan steht als ##-Abschnitt mit TP-n und Vertragsfeldern")
    void ticketPlanRendersContractSection() {
        FactorySpecDocument.Scenario scenario = new FactorySpecDocument.Scenario(
                "AK-1", "Karte", "Karte liegt vor", "Betrag wird erfasst", "Zahlung ist gespeichert");
        FactorySpecDocument.Requirement requirement = new FactorySpecDocument.Requirement(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                "Zahlung",
                "Eine Kartenzahlung wird erfasst.",
                List.of(),
                List.of(),
                List.of(scenario));
        FactorySpecDocument.PlanItem first = new FactorySpecDocument.PlanItem(
                "PAY-1", "Zahlung erfassen", List.of("AK-1"), List.of(), "create", "");
        FactorySpecDocument.PlanItem second = new FactorySpecDocument.PlanItem(
                "PAY-2", "Zahlung bestätigen", List.of("AK-1"), List.of("TP-1"), "create", "");
        FactorySpecDocument document = document(List.of(requirement), List.of(first, second));

        String markdown = renderer.render(document);

        assertThat(markdown).contains(
                "## Ticket-Plan",
                "### TP-1",
                "- **Titel** Zahlung erfassen",
                "- **Requirement** PAY-1",
                "- **Aktion** create",
                "- **Szenarien** AK-1",
                "### TP-2",
                "- **Titel** Zahlung bestätigen",
                "- **Blockiert durch** TP-1",
                "## Ziel",
                "### AK-1");
        assertThat(markdown).doesNotContain(
                "### Ticket-Plan (SpecLab-Snapshot)",
                "Der factory-spec/v1-Importer übernimmt diesen Hintergrundabschnitt nicht in seine Spec-Daten.",
                "Kein Ticket-Plan für diese Version verfügbar.");
        int hintergrund = markdown.indexOf("## Hintergrund");
        int ticketPlan = markdown.indexOf("## Ticket-Plan");
        assertThat(ticketPlan).isGreaterThan(hintergrund);
        assertThat(markdown.substring(hintergrund, ticketPlan)).doesNotContain("### TP-");
    }

    @Test
    @DisplayName("Leerer Ticket-Plan lässt den Abschnitt weg")
    void emptyTicketPlanOmitsSection() {
        FactorySpecDocument document = document(List.of(), List.of());

        String markdown = renderer.render(document);

        assertThat(markdown).doesNotContain("## Ticket-Plan", "### TP-", "Kein Ticket-Plan für diese Version verfügbar.");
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
                "PAY-1", "Zahlung erfassen", List.of("AK-1"), List.of(), "create", "");
        String withPlan = renderer.render(document(List.of(), List.of(planItem)));
        assertThat(checksumLine(withPlan)).isNotEqualTo(checksumLine(first));

        FactorySpecDocument.PlanItem renamed = new FactorySpecDocument.PlanItem(
                "PAY-1", "Zahlung stornieren", List.of("AK-1"), List.of(), "create", "");
        String renamedPlan = renderer.render(document(List.of(), List.of(renamed)));
        assertThat(checksumLine(renamedPlan)).isNotEqualTo(checksumLine(withPlan));
    }

    @Test
    @DisplayName("Checksum-Zeile selbst geht nicht in den Hash ein")
    void checksumLineIsExcludedFromDigest() {
        String normalized = renderer.render(document(List.of(), List.of()))
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        String body = bodyAfterClosingFrontmatter(normalized);
        String digest = sha256Hex(body);

        assertThat(frontmatterIncludingClosingDelimiter(normalized)).contains(checksumLine(normalized));
        assertThat(body).doesNotContain("checksum:");
        assertThat(checksumLine(normalized)).isEqualTo("checksum: sha256:" + digest);
        assertThat(sha256Hex(checksumLine(normalized) + "\n" + body)).isNotEqualTo(digest);

        String replaced = normalized.replace(
                checksumLine(normalized), "checksum: sha256:" + "0".repeat(64));
        assertThat(replaced).isNotEqualTo(normalized);
        assertThat(sha256Hex(bodyAfterClosingFrontmatter(replaced))).isEqualTo(digest);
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

    private static String bodyAfterClosingFrontmatter(String normalized) {
        int closing = closingFrontmatterStart(normalized);
        return normalized.substring(closing + "---\n".length());
    }

    private static String frontmatterIncludingClosingDelimiter(String normalized) {
        int closing = closingFrontmatterStart(normalized);
        return normalized.substring(0, closing + "---\n".length());
    }

    private static int closingFrontmatterStart(String normalized) {
        int searchFrom = normalized.startsWith("---\n") ? 4 : 0;
        int newlineBefore = normalized.indexOf("\n---\n", searchFrom);
        if (newlineBefore < 0) {
            throw new IllegalStateException("factory-spec/v1 ohne schließendes Frontmatter");
        }
        return newlineBefore + 1;
    }

    private static String sha256Hex(String body) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 ist in jeder Java-Laufzeit verfügbar", e);
        }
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
