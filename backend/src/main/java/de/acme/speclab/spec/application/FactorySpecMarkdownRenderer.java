package de.acme.speclab.spec.application;

import de.acme.speclab.spec.application.FactorySpecDocument.Requirement;
import de.acme.speclab.spec.application.FactorySpecDocument.Scenario;
import java.util.List;
import org.springframework.stereotype.Component;

/** Renders the shared Flightdeck/Pontix factory-spec/v1 Markdown contract. */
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

        int criterionNumber = 0;
        for (Requirement requirement : document.requirements()) {
            for (Scenario scenario : requirement.scenarios()) {
                criterionNumber++;
                markdown.append("### AK-").append(criterionNumber).append("\n\n")
                        .append("- **Gegeben** ").append(oneLine(scenario.given())).append('\n')
                        .append("- **Wenn** ").append(oneLine(scenario.when())).append('\n')
                        .append("- **Dann** ").append(oneLine(scenario.then())).append("\n\n");
            }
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
                markdown.append("- AbhÃ¤ngig von: ").append(joinOneLine(requirement.dependsOn())).append('\n');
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
        return markdown.toString();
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
            markdown.append("Kein Ticket-Plan fÃ¼r diese Version verfÃ¼gbar.\n");
            return;
        }
        markdown.append("Der Flightdeck-v1-Importer Ã¼bernimmt diesen Hintergrundabschnitt nicht in seine Spec-Daten.\n\n");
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
}
