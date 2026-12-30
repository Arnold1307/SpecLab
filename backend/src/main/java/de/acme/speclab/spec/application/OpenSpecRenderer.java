package de.acme.speclab.spec.application;

import de.acme.speclab.integration.RepoFile;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Pattern;

@Component
public class OpenSpecRenderer {
    private static final Pattern MODAL = Pattern.compile("\\b(SHALL|MUST)\\b");

    public List<RepoFile> render(SpecView spec, String changeName) {
        String base = "openspec/changes/" + changeName + "/";
        List<RepoFile> files = new ArrayList<>();
        files.add(new RepoFile(base + "proposal.md",
                "## Why\n" + block(spec.why()) + "\n\n## What Changes\n" + block(spec.what()) + "\n\n## Impact\n"
                        + "- Ticket: " + spec.workItemKey() + "\n"));
        files.add(new RepoFile(base + "design.md", "## Design\n" + block(spec.designMd()) + "\n"));
        StringBuilder tasks = new StringBuilder("## 1. Umsetzung\n");
        spec.tasks().forEach(t -> tasks.append("- [").append(t.done() ? "x" : " ").append("] 1.").append(t.seq())
                .append(' ').append(line(t.text())).append('\n'));
        files.add(new RepoFile(base + "tasks.md", tasks.toString()));

        Map<String, StringBuilder> byCapability = new LinkedHashMap<>();
        for (SpecView.RequirementView r : spec.requirements()) {
            StringBuilder sb = byCapability.computeIfAbsent(capability(r.capability()), c -> new StringBuilder("## ADDED Requirements\n"));
            String text = line(r.text());
            if (!MODAL.matcher(text).find()) text = "Das System SHALL: " + text;
            sb.append("\n### Requirement: ").append(line(r.title())).append('\n').append(text).append('\n');
            for (SpecView.ScenarioView s : r.scenarios()) {
                sb.append("\n#### Scenario: ").append(line(s.title())).append('\n')
                  .append("- **GIVEN** ").append(line(s.given())).append('\n')
                  .append("- **WHEN** ").append(line(s.when())).append('\n')
                  .append("- **THEN** ").append(line(s.then())).append('\n');
            }
        }
        byCapability.forEach((cap, sb) -> files.add(new RepoFile(base + "specs/" + cap + "/spec.md", sb.toString())));
        return files;
    }

    /** Einzeilig: Zeilenumbrüche werden Leerzeichen – Überschriften und Aufzählungen bleiben intakt. */
    static String line(String s) {
        return s == null ? "" : s.replaceAll("\\s*\\R\\s*", " ").trim();
    }

    /** Mehrzeilig: Zeilen, die mit # beginnen, werden maskiert, damit keine neuen Überschriften entstehen. */
    static String block(String s) {
        if (s == null || s.isBlank()) return "-";
        return s.lines().map(l -> l.stripLeading().startsWith("#") ? "\\" + l.stripLeading() : l)
                .reduce((a, b) -> a + "\n" + b).orElse("");
    }

    static String capability(String c) {
        String slug = c == null ? "" : c.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return slug.isEmpty() ? "core" : slug;
    }
}
