package de.acme.speclab.spec.application;

import de.acme.speclab.workshop.DecisionView;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
public class SpecQualityService {
    /** Shorter assumptions cannot be checked by a reviewer: no context, no source, no testable claim. */
    static final int MIN_ASSUMPTION_LENGTH = 15;
    static final List<String> VAGUE = List.of("schnell", "benutzerfreundlich", "ggf.", "gegebenenfalls", "etc.", "usw.",
            "sollte", "möglichst", "einfach", "intuitiv", "bei bedarf", "zeitnah");

    public QualityReport assess(SpecView spec, List<DecisionView> decisions, int areasDone) {
        List<QualityReport.Check> checks = List.of(completeness(spec), testability(spec), clarity(spec), coverage(spec, decisions),
                openPoints(decisions), edgeCases(areasDone), sources(spec), dependencies(spec), assumptions(spec));
        String overall = checks.stream().map(QualityReport.Check::level)
                .max(Comparator.comparingInt(l -> List.of("GREEN", "YELLOW", "RED").indexOf(l))).orElse("GREEN");
        return new QualityReport(overall, checks);
    }

    private QualityReport.Check completeness(SpecView spec) {
        if (spec.requirements().isEmpty())
            return check("COMPLETENESS", "Vollständigkeit", "RED",
                    "Die Spec enthält noch keine Anforderungen.", null);
        List<String> missing = new ArrayList<>();
        if (blank(spec.why())) missing.add("Warum");
        if (blank(spec.what())) missing.add("Was");
        if (!missing.isEmpty())
            return check("COMPLETENESS", "Vollständigkeit", "YELLOW",
                    "Projektkontext fehlt für: " + String.join(" und ", missing) + ".", null);
        return check("COMPLETENESS", "Vollständigkeit", "GREEN",
                "Projektkontext und mindestens eine Anforderung sind vorhanden.", null);
    }

    private QualityReport.Check sources(SpecView spec) {
        long cited = spec.requirements().stream().filter(r -> r.sources() != null && !r.sources().isEmpty()).count();
        int total = spec.requirements().size();
        int percent = total == 0 ? 0 : (int) (100 * cited / total);
        return check("SOURCES", "Quellenbezug", percent >= 80 ? "GREEN" : "YELLOW",
            cited + " von " + total + " Anforderungen mit Quellen (" + percent + " %). Annahmen fachlich pruefen.", null);
    }
    private QualityReport.Check testability(SpecView spec) {
        for (var r : spec.requirements()) {
            if (r.scenarios().isEmpty())
                return check("TESTABILITY", "Testbarkeit", "RED", "„" + r.title() + "“ hat noch kein Szenario.", r.id());
            for (var s : r.scenarios())
                if (blank(s.then()))
                    return check("TESTABILITY", "Testbarkeit", "RED", "Im Szenario „" + s.title() + "“ fehlt das „Dann“.", s.id());
        }
        return check("TESTABILITY", "Testbarkeit", "GREEN", "Jede Anforderung hat mindestens ein vollständiges Szenario.", null);
    }

    private QualityReport.Check clarity(SpecView spec) {
        List<String> found = new ArrayList<>();
        UUID first = null;
        for (var r : spec.requirements()) {
            List<String> texts = Stream.concat(Stream.of(r.title(), r.text()),
                    r.scenarios().stream().flatMap(s -> Stream.of(s.title(), s.given(), s.when(), s.then()))).toList();
            for (String t : texts) {
                for (String w : VAGUE) {
                    Matcher m = Pattern.compile("(?iu)(?<![\\p{L}])" + Pattern.quote(w) + "(?![\\p{L}])").matcher(t == null ? "" : t);
                    while (m.find()) { found.add(w); if (first == null) first = r.id(); }
                }
            }
        }
        if (found.isEmpty()) return check("CLARITY", "Eindeutigkeit", "GREEN", "Keine vagen Begriffe gefunden.", null);
        String list = String.join(", ", new LinkedHashSet<>(found));
        return check("CLARITY", "Eindeutigkeit", found.size() >= 3 ? "RED" : "YELLOW",
                found.size() + " vage Begriffe: " + list + ". Besser messbar formulieren.", first);
    }

    private QualityReport.Check coverage(SpecView spec, List<DecisionView> decisions) {
        Set<String> topics = new HashSet<>();
        StringBuilder texts = new StringBuilder();
        for (var r : spec.requirements()) {
            texts.append(r.title()).append(' ').append(r.text()).append(' ');
            r.scenarios().forEach(s -> s.decisionTopics().forEach(t -> topics.add(t.toLowerCase(Locale.ROOT))));
        }
        String all = texts.toString().toLowerCase(Locale.ROOT);
        List<String> missing = decisions.stream().filter(d -> "DECIDED".equals(d.status()))
                .map(DecisionView::topic)
                .filter(t -> !topics.contains(t.toLowerCase(Locale.ROOT)) && !all.contains(t.toLowerCase(Locale.ROOT))).toList();
        if (missing.isEmpty()) return check("COVERAGE", "Abdeckung", "GREEN", "Alle Entscheidungen finden sich in der Spec wieder.", null);
        return check("COVERAGE", "Abdeckung", missing.size() >= 2 ? "RED" : "YELLOW",
                "Ohne Bezug in der Spec: " + String.join(", ", missing) + ".", null);
    }

    private QualityReport.Check openPoints(List<DecisionView> decisions) {
        long open = decisions.stream().filter(d -> "OPEN".equals(d.status())).count();
        String level = open == 0 ? "GREEN" : open <= 2 ? "YELLOW" : "RED";
        return check("OPEN_POINTS", "Offene Punkte", level, open == 0 ? "Keine offenen Punkte." : open + " offene Punkte.", null);
    }

    private QualityReport.Check edgeCases(int areasDone) {
        String level = areasDone >= 6 ? "GREEN" : areasDone >= 4 ? "YELLOW" : "RED";
        return check("EDGE_CASES", "Randfälle", level, areasDone + " von 6 Prüfbereichen abgeschlossen.", null);
    }

    private QualityReport.Check dependencies(SpecView spec) {
        Set<String> keys = new HashSet<>();
        spec.requirements().forEach(r -> { if (r.requirementKey() != null) keys.add(r.requirementKey()); });
        for (var r : spec.requirements()) {
            for (String dep : r.dependsOn()) {
                if (dep != null && dep.equals(r.requirementKey()))
                    return check("DEPENDENCIES", "Abhängigkeiten", "RED",
                            "„" + r.title() + "“ hängt von sich selbst ab.", r.id());
                if (dep == null || !keys.contains(dep))
                    return check("DEPENDENCIES", "Abhängigkeiten", "RED",
                            "„" + r.title() + "“ hängt von „" + dep + "“ ab, das in dieser Spec nicht existiert.", r.id());
            }
        }
        return check("DEPENDENCIES", "Abhängigkeiten", "GREEN", "Alle Abhängigkeiten zeigen auf vorhandene Anforderungen.", null);
    }

    private QualityReport.Check assumptions(SpecView spec) {
        long weak = spec.assumptions().stream().filter(a -> blank(a) || a.strip().length() < MIN_ASSUMPTION_LENGTH).count();
        if (weak == 0) return check("ASSUMPTIONS", "Annahmen", "GREEN", "Alle Annahmen sind ausformuliert.", null);
        return check("ASSUMPTIONS", "Annahmen", "YELLOW",
                weak + " Annahme(n) zu knapp formuliert, um sie fachlich zu prüfen.", null);
    }

    private static QualityReport.Check check(String code, String label, String level, String reason, UUID anchor) {
        return new QualityReport.Check(code, label, level, reason, anchor);
    }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
