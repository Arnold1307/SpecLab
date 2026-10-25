package de.acme.speclab.spec.application;

import de.acme.speclab.spec.application.SpecView.RequirementView;
import de.acme.speclab.spec.application.SpecView.ScenarioView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Structural comparison of two versions of one spec. Requirements are matched by their key, falling back to the
 * title for keyless requirements. Only facts that a reviewer must re-approve are reported: purpose, scope,
 * requirement text, sources, dependencies, scenarios and assumptions.
 */
public record SpecComparison(int fromVersion, int toVersion, boolean purposeChanged, boolean scopeChanged,
                             List<String> addedRequirements, List<String> removedRequirements,
                             List<RequirementChange> changedRequirements,
                             List<String> addedAssumptions, List<String> removedAssumptions) {

    /** Which parts of one requirement differ between the two versions. Field names are stable API values. */
    public record RequirementChange(String requirement, List<String> fields) {}

    public static SpecComparison between(SpecView from, SpecView to) {
        Map<String, RequirementView> before = index(from.requirements());
        Map<String, RequirementView> after = index(to.requirements());

        List<String> added = after.keySet().stream().filter(k -> !before.containsKey(k))
                .map(k -> after.get(k).title()).toList();
        List<String> removed = before.keySet().stream().filter(k -> !after.containsKey(k))
                .map(k -> before.get(k).title()).toList();
        List<RequirementChange> changed = new ArrayList<>();
        for (String key : before.keySet()) {
            RequirementView old = before.get(key);
            RequirementView current = after.get(key);
            if (current == null) continue;
            List<String> fields = changedFields(old, current);
            if (!fields.isEmpty()) changed.add(new RequirementChange(current.title(), fields));
        }

        return new SpecComparison(from.versionNo(), to.versionNo(),
                !Objects.equals(clean(from.why()), clean(to.why())),
                !Objects.equals(clean(from.what()), clean(to.what())),
                added, removed, changed,
                difference(to.assumptions(), from.assumptions()),
                difference(from.assumptions(), to.assumptions()));
    }

    private static Map<String, RequirementView> index(List<RequirementView> requirements) {
        Map<String, RequirementView> byKey = new LinkedHashMap<>();
        for (RequirementView r : requirements) {
            byKey.put(r.requirementKey() != null ? r.requirementKey() : "title:" + r.title(), r);
        }
        return byKey;
    }

    private static List<String> changedFields(RequirementView old, RequirementView current) {
        List<String> fields = new ArrayList<>();
        if (!Objects.equals(clean(old.title()), clean(current.title()))) fields.add("TITLE");
        if (!Objects.equals(clean(old.text()), clean(current.text()))) fields.add("TEXT");
        if (!Objects.equals(old.sources(), current.sources())) fields.add("SOURCES");
        if (!Objects.equals(old.dependsOn(), current.dependsOn())) fields.add("DEPENDENCIES");
        if (!scenarioKeys(old.scenarios()).equals(scenarioKeys(current.scenarios()))) fields.add("SCENARIOS");
        return fields;
    }

    private static Set<String> scenarioKeys(List<ScenarioView> scenarios) {
        return scenarios.stream()
                .map(s -> clean(s.title()) + "|" + clean(s.given()) + "|" + clean(s.when()) + "|" + clean(s.then()))
                .collect(Collectors.toSet());
    }

    private static List<String> difference(List<String> minuend, List<String> subtrahend) {
        Set<String> others = subtrahend.stream().map(SpecComparison::clean).collect(Collectors.toSet());
        return minuend.stream().filter(a -> !others.contains(clean(a))).toList();
    }

    private static String clean(String s) { return s == null ? "" : s.strip(); }
}
