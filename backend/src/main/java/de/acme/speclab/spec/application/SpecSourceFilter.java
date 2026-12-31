package de.acme.speclab.spec.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Prüft Quellenangaben einer Spec: nur Wissensbasis-Verweise des eigenen Projekts ("kb:&lt;uuid&gt;")
 * und Code-Stellen im Format "Pfad:Zeile" bleiben erhalten. Alles andere wird verworfen, damit
 * keine erfundenen Quellen in der Spec landen.
 */
public final class SpecSourceFilter {

    static final int MAX_SOURCES = 8;
    private static final Pattern KB_REF = Pattern.compile("^kb:([0-9a-fA-F-]{36})$");
    private static final Pattern CODE_REF = Pattern.compile("^[\\w./-]+\\.[A-Za-z0-9]+:\\d+$");

    private SpecSourceFilter() {}

    public static List<String> valid(List<String> raw, Set<UUID> knowledgeIds) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .filter(s -> isKnownKnowledge(s, knowledgeIds) || CODE_REF.matcher(s).matches())
                .distinct()
                .limit(MAX_SOURCES)
                .toList();
    }

    /**
     * Entfernt ungültige Quellen je Anforderung. Eine Anforderung ohne gültige Quelle bleibt erhalten,
     * wird aber zusätzlich als Annahme ("Titel: Text") ausgewiesen, damit nichts unbelegt als Fakt erscheint.
     */
    public static SpecDraft sanitize(SpecDraft draft, Set<UUID> knowledgeIds) {
        if (draft == null || draft.requirements() == null) return draft;
        List<String> assumptions = new ArrayList<>(draft.assumptions() == null ? List.of() : draft.assumptions());
        List<SpecDraft.RequirementDraft> requirements = new ArrayList<>();
        for (SpecDraft.RequirementDraft r : draft.requirements()) {
            List<String> ok = valid(r.sources(), knowledgeIds);
            if (ok.isEmpty()) {
                String line = r.title() + ": " + r.text();
                if (!assumptions.contains(line)) assumptions.add(line);
            }
            requirements.add(new SpecDraft.RequirementDraft(r.capability(), r.title(), r.text(), r.scenarios(), ok));
        }
        return new SpecDraft(draft.why(), draft.what(), requirements, draft.designMd(), draft.tasks(), assumptions);
    }

    private static boolean isKnownKnowledge(String ref, Set<UUID> knowledgeIds) {
        var m = KB_REF.matcher(ref);
        if (!m.matches()) return false;
        try {
            return knowledgeIds.contains(UUID.fromString(m.group(1)));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
