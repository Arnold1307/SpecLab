package de.acme.speclab.spec.application;

import de.acme.speclab.spec.application.FactorySpecDocument.Requirement;
import de.acme.speclab.spec.application.FactorySpecDocument.Scenario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Component;

/** Renders the shared Pontix factory-spec/v1 Markdown contract. */
@Component
public class FactorySpecMarkdownRenderer {

    public String render(FactorySpecDocument document) {
        StringBuilder markdown = new StringBuilder();
        markdown.append("---\n")
                .append("format: ").append(FactorySpecDocument.FORMAT).append('\n')
                .append("ref: ").append(yamlScalar(document.workItemKey())).append('\n')
                .append("title: ").append(yamlScalar(document.title())).append('\n')
                .append("version: ").append(document.versionNo()).append('\n')
                .append("state: approved\n")
                .append("---\n\n")
                .append("## Ziel\n\n")
                .append(oneLine(document.what())).append("\n\n")
                .append("## Nicht-Ziele\n\n")
                .append("## Akzeptanzkriterien\n\n");

        List<Scenario> allScenarios = document.requirements().stream()
                .flatMap(r -> r.scenarios().stream())
                .sorted(java.util.Comparator.comparingInt(FactorySpecMarkdownRenderer::criterionIndex))
                .toList();

        int fallbackNumber = 0;
        for (Scenario scenario : allScenarios) {
            fallbackNumber++;
            String id = scenario.criterionId() != null && !scenario.criterionId().isBlank()
                    ? scenario.criterionId()
                    : "AK-" + fallbackNumber;
            markdown.append("### ").append(id).append("\n\n")
                    .append("- **Gegeben** ").append(oneLine(scenario.given())).append('\n')
                    .append("- **Wenn** ").append(oneLine(scenario.when())).append('\n')
                    .append("- **Dann** ").append(oneLine(scenario.then())).append("\n\n");
        }

        markdown.append("## Hintergrund\n\n")
                .append("### SpecLab-Metadaten\n\n")
                .append("- Spec-Version-ID: ").append(document.specVersionId()).append('\n')
                .append("- SpecLab-Status: ").append(document.status()).append("\n\n")
                .append("### Warum\n\n");
        appendQuoted(markdown, document.why());

        markdown.append("\n### Design\n\n");
        appendQuoted(markdown, document.designMd());

        markdown.append("\n### Anforderungen und Quellen\n\n");
        for (Requirement requirement : document.requirements()) {
            markdown.append("#### ").append(oneLine(requirement.title())).append("\n\n")
                    .append("- Requirement-Key: ").append(requirement.key()).append('\n');
            if (!requirement.sources().isEmpty()) {
                markdown.append("- Quellen: ").append(joinOneLine(requirement.sources())).append('\n');
            }
            if (!requirement.dependsOn().isEmpty()) {
                markdown.append("- Abhängig von: ").append(joinOneLine(requirement.dependsOn())).append('\n');
            }
            markdown.append('\n');
            appendQuoted(markdown, requirement.text());
            markdown.append('\n');
        }

        appendList(markdown, "Annahmen", document.assumptions());
        markdown.append("\n### Entscheidungen\n\n");
        if (document.decisions().isEmpty()) {
            markdown.append("Keine.\n");
        } else {
            document.decisions().forEach(d -> markdown.append("- [").append(oneLine(d.status())).append("] ")
                    .append(oneLine(d.topic())).append(": ").append(oneLine(d.text())).append('\n'));
        }

        appendKnowledge(markdown, "Glossar", "GLOSSARY", document.knowledge());
        appendKnowledge(markdown, "Standards", "STANDARD", document.knowledge());
        appendTicketPlan(markdown, document.ticketPlan());
        return withChecksum(markdown.toString());
    }

    /**
     * Inserts {@code checksum: sha256:<hex>} immediately before the closing frontmatter delimiter.
     * The digest covers only the body after that delimiter, so the line is not part of its own input.
     */
    private static String withChecksum(String markdown) {
        String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
        int closing = closingFrontmatterStart(normalized);
        String body = normalized.substring(closing + "---\n".length());
        String checksumLine = "checksum: " + sha256(body) + "\n";
        return normalized.substring(0, closing) + checksumLine + normalized.substring(closing);
    }

    private static int closingFrontmatterStart(String normalized) {
        int searchFrom = normalized.startsWith("---\n") ? 4 : 0;
        int newlineBefore = normalized.indexOf("\n---\n", searchFrom);
        if (newlineBefore < 0) {
            throw new IllegalStateException("factory-spec/v1 ohne schließendes Frontmatter");
        }
        return newlineBefore + 1;
    }

    private static String sha256(String body) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 ist in jeder Java-Laufzeit verfügbar", e);
        }
    }

    private static void appendList(StringBuilder markdown, String title, List<String> values) {
        markdown.append("\n### ").append(title).append("\n\n");
        if (values.isEmpty()) {
            markdown.append("Keine.\n");
        } else {
            values.forEach(value -> markdown.append("- ").append(oneLine(value)).append('\n'));
        }
    }

    private static void appendKnowledge(StringBuilder markdown, String heading, String kind,
                                        List<FactorySpecDocument.KnowledgeItem> entries) {
        markdown.append("\n### ").append(heading).append("\n\n");
        List<FactorySpecDocument.KnowledgeItem> selected = entries.stream().filter(e -> kind.equals(e.kind())).toList();
        if (selected.isEmpty()) {
            markdown.append("Keine.\n");
            return;
        }
        for (FactorySpecDocument.KnowledgeItem entry : selected) {
            markdown.append("#### ").append(oneLine(entry.title())).append("\n\n");
            appendQuoted(markdown, entry.text());
            markdown.append('\n');
        }
    }

    private static void appendTicketPlan(StringBuilder markdown, List<FactorySpecDocument.PlanItem> items) {
        markdown.append("\n### Ticket-Plan (SpecLab-Snapshot)\n\n");
        if (items.isEmpty()) {
            markdown.append("Kein Ticket-Plan für diese Version verfügbar.\n");
            return;
        }
        markdown.append("Der factory-spec/v1-Importer übernimmt diesen Hintergrundabschnitt nicht in seine Spec-Daten.\n\n");
        for (FactorySpecDocument.PlanItem item : items) {
            markdown.append("#### ").append(oneLine(item.title())).append("\n\n")
                    .append("- Requirement-Key: ").append(oneLine(item.requirementKey())).append('\n')
                    .append("- Aktion: ").append(oneLine(item.action())).append('\n');
            if (!item.scenarioTitles().isEmpty()) {
                markdown.append("- Szenarien: ").append(joinOneLine(item.scenarioTitles())).append('\n');
            }
            if (!item.blockedBy().isEmpty()) {
                markdown.append("- Blockiert durch: ").append(joinOneLine(item.blockedBy())).append('\n');
            }
            if (!item.ticketKey().isBlank()) {
                markdown.append("- Ticket: ").append(oneLine(item.ticketKey())).append('\n');
            }
            markdown.append('\n');
        }
    }

    private static void appendQuoted(StringBuilder markdown, String text) {
        if (text == null || text.isBlank()) {
            markdown.append("> Keine Angaben.\n");
            return;
        }
        for (String line : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            markdown.append("> ").append(line).append('\n');
        }
    }

    private static String yamlScalar(String value) {
        return "'" + oneLine(value).replace("'", "''") + "'";
    }

    private static String joinOneLine(List<String> values) {
        return values.stream().map(FactorySpecMarkdownRenderer::oneLine)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String oneLine(String value) {
        return value == null ? "" : value.replace('\r', ' ').replace('\n', ' ').replaceAll("\\s+", " ").trim();
    }

    static int criterionIndex(Scenario s) {
        if (s == null || s.criterionId() == null) return Integer.MAX_VALUE;
        if (s.criterionId().startsWith("AK-")) {
            try {
                return Integer.parseInt(s.criterionId().substring(3));
            } catch (NumberFormatException ignored) {}
        }
        return Integer.MAX_VALUE;
    }
}
