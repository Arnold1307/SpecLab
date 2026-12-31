package de.acme.speclab.spec.application;

import de.acme.speclab.spec.domain.Requirement;
import de.acme.speclab.spec.domain.Scenario;
import de.acme.speclab.spec.domain.SpecVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Weist Akzeptanzkriterien stabile IDs (AK-1, AK-2, ...) über Spec-Versionen hinweg zu.
 * Verwendet primär persistierte Kriterien-Nummern/Schlüssel, unterstützt als Fallback
 * deterministische semantische Hashes aus Gegeben/Wenn/Dann.
 */
@Component
public class CriterionIdResolver {

    public Map<UUID, String> resolve(SpecVersion current, List<SpecVersion> history) {
        if (current == null) {
            return Map.of();
        }

        List<SpecVersion> orderedHistory = new ArrayList<>();
        if (history != null) {
            orderedHistory.addAll(history.stream()
                    .filter(Objects::nonNull)
                    .filter(v -> v.getVersionNo() <= current.getVersionNo())
                    .toList());
        }
        if (orderedHistory.stream().noneMatch(v -> v.getId().equals(current.getId()))) {
            orderedHistory.add(current);
        }
        orderedHistory.sort(Comparator.comparingInt(SpecVersion::getVersionNo));

        Map<UUID, Integer> byScenarioKey = new HashMap<>();
        Map<String, Integer> bySemanticHash = new HashMap<>();
        Map<String, Integer> byTitle = new HashMap<>();
        int maxCriterionNumber = 0;

        for (SpecVersion version : orderedHistory) {
            List<Scenario> scenarios = version.getRequirements().stream()
                    .sorted(Comparator.comparingInt(Requirement::getSeq))
                    .flatMap(r -> r.getScenarios().stream().sorted(Comparator.comparingInt(Scenario::getSeq)))
                    .toList();

            // 1. Bereits vergebene Kriteriennummern erfassen
            for (Scenario s : scenarios) {
                if (s.getCriterionNumber() != null && s.getCriterionNumber() > 0) {
                    int num = s.getCriterionNumber();
                    maxCriterionNumber = Math.max(maxCriterionNumber, num);
                    if (s.getScenarioKey() != null) {
                        byScenarioKey.put(s.getScenarioKey(), num);
                    }
                    bySemanticHash.put(semanticHash(s), num);
                    byTitle.put(titleKey(s), num);
                }
            }

            // 2. Szenarien ohne Nummer gegen vorherige Stände matchen
            for (Scenario s : scenarios) {
                if (s.getCriterionNumber() == null || s.getCriterionNumber() <= 0) {
                    Integer matchedNum = null;
                    if (s.getScenarioKey() != null && byScenarioKey.containsKey(s.getScenarioKey())) {
                        matchedNum = byScenarioKey.get(s.getScenarioKey());
                    } else if (bySemanticHash.containsKey(semanticHash(s))) {
                        matchedNum = bySemanticHash.get(semanticHash(s));
                    } else if (byTitle.containsKey(titleKey(s))) {
                        matchedNum = byTitle.get(titleKey(s));
                    }

                    if (matchedNum != null) {
                        s.assignCriterionNumber(matchedNum);
                        maxCriterionNumber = Math.max(maxCriterionNumber, matchedNum);
                        if (s.getScenarioKey() != null) {
                            byScenarioKey.put(s.getScenarioKey(), matchedNum);
                        }
                        bySemanticHash.put(semanticHash(s), matchedNum);
                        byTitle.put(titleKey(s), matchedNum);
                    }
                }
            }

            // 3. Neue Szenarien fortlaufend nummerieren
            for (Scenario s : scenarios) {
                if (s.getCriterionNumber() == null || s.getCriterionNumber() <= 0) {
                    int nextNum = ++maxCriterionNumber;
                    s.assignCriterionNumber(nextNum);
                    if (s.getScenarioKey() != null) {
                        byScenarioKey.put(s.getScenarioKey(), nextNum);
                    }
                    bySemanticHash.put(semanticHash(s), nextNum);
                    byTitle.put(titleKey(s), nextNum);
                }
            }
        }

        Map<UUID, String> result = new LinkedHashMap<>();
        for (Requirement r : current.getRequirements()) {
            for (Scenario s : r.getScenarios()) {
                int num = s.getCriterionNumber() != null && s.getCriterionNumber() > 0
                        ? s.getCriterionNumber()
                        : 1;
                result.put(s.getId(), "AK-" + num);
            }
        }
        return result;
    }

    public static String semanticHash(Scenario s) {
        return clean(s.getGiven()) + "|" + clean(s.getWhen()) + "|" + clean(s.getThen());
    }

    public static String titleKey(Scenario s) {
        String reqTitle = s.getRequirement() != null ? clean(s.getRequirement().getTitle()) : "";
        return reqTitle + "::" + clean(s.getTitle());
    }

    public static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
