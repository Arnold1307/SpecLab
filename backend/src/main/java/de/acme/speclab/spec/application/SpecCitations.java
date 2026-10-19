package de.acme.speclab.spec.application;

import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.workshop.DecisionView;
import java.util.*;
import java.util.regex.Pattern;

/** Keeps only source identifiers actually supplied to this generation call. */
final class SpecCitations {
    static SpecDraft cite(SpecDraft draft, String kb, WorkItemView item, List<DecisionView> decisions, ModelRef model) {
        Set<String> allowed = new HashSet<>();
        allowed.add("ticket:" + item.key());
        decisions.forEach(d -> allowed.add("decision:" + d.id()));
        var matcher = Pattern.compile("\\[kb:([0-9a-fA-F-]{36})\\]").matcher(kb);
        while (matcher.find()) allowed.add("kb:" + matcher.group(1));
        List<String> assumptions = new ArrayList<>();
        if (draft.assumptions() != null) draft.assumptions().stream().filter(Objects::nonNull)
            .filter(s -> !s.isBlank()).forEach(assumptions::add);
        var requirements = draft.requirements().stream().map(r -> {
            List<String> sources = r.sources() == null ? List.of() : r.sources().stream()
                .filter(Objects::nonNull).filter(allowed::contains).distinct().toList();
            String assumption = r.assumption();
            if (sources.isEmpty() && (assumption == null || assumption.isBlank()))
                assumption = "Nicht durch bereitgestellte Quellen belegt; fachlich bestaetigen.";
            String text = r.text();
            if (!sources.isEmpty()) text += "\n\nQuellen: " + String.join(", ", sources);
            if (assumption != null && !assumption.isBlank()) {
                text += "\n\nAnnahme: " + assumption;
                assumptions.add(r.title() + ": " + assumption);
            }
            return new SpecDraft.RequirementDraft(r.capability(), r.title(), text, r.scenarios(), sources, assumption);
        }).toList();
        String design = (draft.designMd() == null ? "" : draft.designMd()) + "\n\n## Annahmen\n"
            + (assumptions.isEmpty() ? "Keine unbelegten Anforderungen angegeben." : "- " + String.join("\n- ", assumptions))
            + "\n\n## KI-Modell\n" + model.provider() + " / " + model.model()
            + "\n\nCode-Kontext: Fuer diesen Aufruf sind keine projektbezogenen Code-Quellen verfuegbar.";
        return new SpecDraft(draft.why(), draft.what(), requirements, design, draft.tasks(), assumptions);
    }
}
