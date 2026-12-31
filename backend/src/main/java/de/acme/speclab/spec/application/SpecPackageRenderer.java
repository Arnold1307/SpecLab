package de.acme.speclab.spec.application;

import de.acme.speclab.shared.KnowledgeContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Schreibt eine Spec-Version als ein Markdown-Paket. Versions-ID, Status, Quellen und Annahmen stehen immer drin. */
@Component
public class SpecPackageRenderer {

    public record ScenarioEntry(String title, String given, String when, String then) {}

    public record RequirementEntry(UUID requirementKey, String title, String text, List<String> sources,
                                   List<String> dependsOn, List<ScenarioEntry> scenarios) {}

    public record DecisionEntry(String topic, String status, String text) {}

    public record PackageInput(String workItemKey, UUID specVersionId, int versionNo, String status, String why, String what,
                               List<String> assumptions, List<RequirementEntry> requirements, List<DecisionEntry> decisions,
                               List<KnowledgeContext.AcceptedEntry> knowledge) {}

    public String render(PackageInput in) {
        StringBuilder md = new StringBuilder();
        md.append("# ").append(in.workItemKey()).append(" – Spec v").append(in.versionNo()).append("\n\n");
        md.append("Versions-ID: ").append(in.specVersionId()).append("\n");
        md.append("Status: ").append(in.status()).append("\n");
        if ("SUPERSEDED".equals(in.status())) {
            md.append("\n**Veraltet:** Es gibt eine neuere Version. Diese Fassung bleibt zum Nachschlagen erhalten.\n");
        }
        md.append("\n## Warum\n\n").append(nz(in.why())).append("\n");
        md.append("\n## Was\n\n").append(nz(in.what())).append("\n");

        md.append("\n## Anforderungen\n");
        if (in.requirements().isEmpty()) md.append("\nKeine.\n");
        for (RequirementEntry r : in.requirements()) {
            md.append("\n### ").append(TitleText.oneLine(r.title(), Integer.MAX_VALUE)).append("\n\n");
            md.append(nz(r.text())).append("\n\n");
            md.append("Schlüssel: ").append(r.requirementKey()).append("\n");
            md.append("Quellen: ").append(r.sources().isEmpty() ? "keine" : String.join(", ", r.sources())).append("\n");
            if (!r.dependsOn().isEmpty()) md.append("Abhängig von: ").append(String.join(", ", r.dependsOn())).append("\n");
            for (ScenarioEntry s : r.scenarios()) {
                md.append("\n- **").append(s.title()).append("**: Gegeben ").append(s.given())
                        .append(", wenn ").append(s.when()).append(", dann ").append(s.then()).append("\n");
            }
        }

        md.append("\n## Annahmen\n\n");
        if (in.assumptions().isEmpty()) md.append("Keine.\n");
        in.assumptions().forEach(a -> md.append("- ").append(a).append("\n"));

        md.append("\n## Entscheidungen\n\n");
        if (in.decisions().isEmpty()) md.append("Keine.\n");
        in.decisions().forEach(d -> md.append("- [").append(d.status()).append("] ").append(d.topic())
                .append(": ").append(nz(d.text())).append("\n"));

        appendKnowledge(md, "Glossar", "GLOSSARY", in.knowledge());
        appendKnowledge(md, "Standards", "STANDARD", in.knowledge());
        return md.toString();
    }

    private static void appendKnowledge(StringBuilder md, String heading, String kind, List<KnowledgeContext.AcceptedEntry> all) {
        md.append("\n## ").append(heading).append("\n");
        List<KnowledgeContext.AcceptedEntry> items = all.stream().filter(e -> kind.equals(e.kind())).toList();
        if (items.isEmpty()) md.append("\nKeine.\n");
        for (KnowledgeContext.AcceptedEntry e : items) {
            md.append("\n### ").append(e.title()).append("\n\n").append(nz(e.text())).append("\n");
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
