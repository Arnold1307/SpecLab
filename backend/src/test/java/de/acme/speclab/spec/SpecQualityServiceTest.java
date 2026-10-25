package de.acme.speclab.spec;

import de.acme.speclab.spec.application.QualityReport;
import de.acme.speclab.spec.application.SpecQualityService;
import de.acme.speclab.spec.application.SpecView;
import de.acme.speclab.spec.application.SpecView.*;
import de.acme.speclab.workshop.DecisionView;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class SpecQualityServiceTest {
    final SpecQualityService quality = new SpecQualityService();

    static ScenarioView sc(String then, String... topics) {
        return new ScenarioView(UUID.randomUUID(), "S", "gegeben", "wenn", then, "GENERATED", List.of(topics));
    }
    static SpecView spec(List<RequirementView> reqs) {
        return new SpecView(UUID.randomUUID(), "K", 1, "DRAFT", "w", "w", "", false, false, null, null, reqs, List.of(), List.of(), List.of());
    }
    static DecisionView decided(String topic) { return new DecisionView(UUID.randomUUID(), topic, "x", "DECIDED"); }
    static DecisionView open(String text) { return new DecisionView(UUID.randomUUID(), text, text, "OPEN"); }
    static String level(QualityReport r, String code) {
        return r.checks().stream().filter(c -> c.code().equals(code)).findFirst().orElseThrow().level();
    }

    @Test
    void allGreen() {
        var s = spec(List.of(new RequirementView(UUID.randomUUID(), "p", "R", "Das System SHALL x.", List.of(sc("y", "A")),
                List.of("kb:" + UUID.randomUUID()))));
        QualityReport r = quality.assess(s, List.of(decided("A")), 6);
        assertThat(r.overall()).isEqualTo("GREEN");
        assertThat(r.checks()).hasSize(9);
        assertThat(level(r, "COMPLETENESS")).isEqualTo("GREEN");
    }

    @Test
    void emptySpecCannotPassCompletenessGate() {
        var empty = new SpecView(UUID.randomUUID(), "K", 1, "DRAFT", "w", "w", "", false,
                false, null, null, List.of(), List.of(), List.of(), List.of());
        var report = quality.assess(empty, List.of(), 6);
        assertThat(level(report, "COMPLETENESS")).isEqualTo("RED");
        assertThat(report.overall()).isEqualTo("RED");
    }

    @Test
    void missingPurposeOrScopeIsFlagged() {
        var incomplete = new SpecView(UUID.randomUUID(), "K", 1, "DRAFT", " ", null, "", false,
                false, null, null, List.of(new RequirementView(UUID.randomUUID(), "p", "R", "Das System SHALL x.",
                List.of(sc("y")))), List.of(), List.of(), List.of());
        var report = quality.assess(incomplete, List.of(), 6);
        assertThat(level(report, "COMPLETENESS")).isEqualTo("YELLOW");
        assertThat(report.checks().stream().filter(c -> c.code().equals("COMPLETENESS")).findFirst().orElseThrow().reason())
                .contains("Warum und Was");
    }

    @Test
    void requirementWithoutScenarioIsRed() {
        UUID id = UUID.randomUUID();
        var s = spec(List.of(new RequirementView(id, "p", "R", "Das System SHALL x.", List.of())));
        QualityReport r = quality.assess(s, List.of(), 6);
        assertThat(level(r, "TESTABILITY")).isEqualTo("RED");
        assertThat(r.checks().stream().filter(c -> c.code().equals("TESTABILITY")).findFirst().orElseThrow().anchorId())
                .isEqualTo(id);
        assertThat(r.overall()).isEqualTo("RED");
    }

    @Test
    void vagueWordsCountAcrossTexts() {
        var one = spec(List.of(new RequirementView(UUID.randomUUID(), "p", "R", "Das System SHALL schnell reagieren.", List.of(sc("ok")))));
        assertThat(level(quality.assess(one, List.of(), 6), "CLARITY")).isEqualTo("YELLOW");
        var three = spec(List.of(new RequirementView(UUID.randomUUID(), "p", "R",
                "Das System SHALL schnell, benutzerfreundlich und ggf. sofort reagieren.", List.of(sc("ok")))));
        assertThat(level(quality.assess(three, List.of(), 6), "CLARITY")).isEqualTo("RED");
    }

    @Test
    void coverageOpenPointsAndEdgeCases() {
        var s = spec(List.of(new RequirementView(UUID.randomUUID(), "p", "R", "Das System SHALL x.", List.of(sc("y", "A")))));
        QualityReport r = quality.assess(s, List.of(decided("A"), decided("B"), decided("C"), open("o1")), 4);
        assertThat(level(r, "COVERAGE")).isEqualTo("RED");
        assertThat(level(r, "OPEN_POINTS")).isEqualTo("YELLOW");
        assertThat(level(r, "EDGE_CASES")).isEqualTo("YELLOW");
        assertThat(level(quality.assess(s, List.of(decided("A")), 3), "EDGE_CASES")).isEqualTo("RED");
    }

    static RequirementView keyed(String key, List<String> dependsOn) {
        return new RequirementView(UUID.randomUUID(), key, "p", "R", "Das System SHALL x.", List.of(sc("y", "A")),
                List.of("kb:1"), dependsOn);
    }
    static SpecView withAssumptions(List<RequirementView> reqs, List<String> assumptions) {
        return new SpecView(UUID.randomUUID(), "K", 1, "DRAFT", "w", "w", "", false, false, null, null, reqs,
                List.of(), List.of(), List.of(), assumptions);
    }

    @Test
    void unresolvedDependencyIsRedAndAnchoredToTheRequirement() {
        var req = keyed("R-2", List.of("R-9"));
        var r = quality.assess(withAssumptions(List.of(req), List.of("Ein vollständig ausformulierter Satz.")), List.of(decided("A")), 6);
        assertThat(level(r, "DEPENDENCIES")).isEqualTo("RED");
        assertThat(r.checks().stream().filter(c -> c.code().equals("DEPENDENCIES")).findFirst().orElseThrow().anchorId())
                .isEqualTo(req.id());
    }

    @Test
    void dependencyOnExistingRequirementIsGreen() {
        var r = quality.assess(withAssumptions(List.of(keyed("R-1", List.of()), keyed("R-2", List.of("R-1"))),
                List.of("Ein vollständig ausformulierter Satz.")), List.of(decided("A")), 6);
        assertThat(level(r, "DEPENDENCIES")).isEqualTo("GREEN");
    }

    @Test
    void selfDependencyIsRed() {
        var r = quality.assess(withAssumptions(List.of(keyed("R-1", List.of("R-1"))), List.of()), List.of(), 6);
        assertThat(level(r, "DEPENDENCIES")).isEqualTo("RED");
    }

    @Test
    void shortOrBlankAssumptionsAreYellow() {
        var r = quality.assess(withAssumptions(List.of(keyed("R-1", List.of())),
                List.of("ok", "  ", "Der Nutzer ist im Projekt angemeldet.")), List.of(decided("A")), 6);
        assertThat(level(r, "ASSUMPTIONS")).isEqualTo("YELLOW");
        assertThat(r.checks().stream().filter(c -> c.code().equals("ASSUMPTIONS")).findFirst().orElseThrow().reason())
                .startsWith("2 Annahme(n)");
    }

    @Test
    void fullyFormulatedAssumptionsAreGreen() {
        var r = quality.assess(withAssumptions(List.of(keyed("R-1", List.of())),
                List.of("Der Nutzer ist im Projekt angemeldet.")), List.of(decided("A")), 6);
        assertThat(level(r, "ASSUMPTIONS")).isEqualTo("GREEN");
    }
}
