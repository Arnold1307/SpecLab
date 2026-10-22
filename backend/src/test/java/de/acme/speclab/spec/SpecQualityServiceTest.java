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
        assertThat(r.checks()).hasSize(6);
    }

    @Test
    void requirementWithoutScenarioIsRed() {
        UUID id = UUID.randomUUID();
        var s = spec(List.of(new RequirementView(id, "p", "R", "Das System SHALL x.", List.of())));
        QualityReport r = quality.assess(s, List.of(), 6);
        assertThat(level(r, "TESTABILITY")).isEqualTo("RED");
        assertThat(r.checks().get(0).anchorId()).isEqualTo(id);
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
}
