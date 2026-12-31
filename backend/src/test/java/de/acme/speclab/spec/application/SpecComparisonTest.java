package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.spec.application.SpecView.RequirementView;
import de.acme.speclab.spec.application.SpecView.ScenarioView;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpecComparisonTest {

    static ScenarioView scenario(String title, String then) {
        return new ScenarioView(UUID.randomUUID(), title, "gegeben", "wenn", then, "GENERATED", List.of());
    }

    static RequirementView req(String key, String title, String text, List<ScenarioView> scenarios, List<String> dependsOn) {
        return new RequirementView(UUID.randomUUID(), key, "cap", title, text, scenarios, List.of("kb:1"), dependsOn);
    }

    static SpecView spec(int versionNo, String why, List<RequirementView> reqs, List<String> assumptions) {
        return new SpecView(UUID.randomUUID(), "K", versionNo, "APPROVED", why, "was", "", false, false, null, null,
                reqs, List.of(), List.of(), List.of(), assumptions);
    }

    @Test
    void identicalVersionsHaveNoDifferences() {
        var v = spec(1, "warum", List.of(req("R-1", "Login", "Das System SHALL x.", List.of(scenario("S", "y")), List.of())),
                List.of("Der Nutzer ist angemeldet."));
        var c = SpecComparison.between(v, v);
        assertThat(c.purposeChanged()).isFalse();
        assertThat(c.addedRequirements()).isEmpty();
        assertThat(c.removedRequirements()).isEmpty();
        assertThat(c.changedRequirements()).isEmpty();
        assertThat(c.addedAssumptions()).isEmpty();
        assertThat(c.removedAssumptions()).isEmpty();
    }

    @Test
    void reportsAddedAndRemovedRequirementsByKey() {
        var before = spec(1, "w", List.of(req("R-1", "Login", "t", List.of(), List.of())), List.of());
        var after = spec(2, "w", List.of(req("R-2", "Logout", "t", List.of(), List.of())), List.of());
        var c = SpecComparison.between(before, after);
        assertThat(c.fromVersion()).isEqualTo(1);
        assertThat(c.toVersion()).isEqualTo(2);
        assertThat(c.addedRequirements()).containsExactly("Logout");
        assertThat(c.removedRequirements()).containsExactly("Login");
    }

    @Test
    void namesTheChangedFieldsOfAMatchedRequirement() {
        var before = spec(1, "w", List.of(req("R-1", "Login", "Alt.", List.of(scenario("S", "y")), List.of())), List.of());
        var after = spec(2, "w", List.of(req("R-1", "Login", "Neu.", List.of(scenario("S", "z")), List.of("R-0"))),
                List.of());
        var change = SpecComparison.between(before, after).changedRequirements().get(0);
        assertThat(change.requirement()).isEqualTo("Login");
        assertThat(change.fields()).containsExactly("TEXT", "DEPENDENCIES", "SCENARIOS");
    }

    @Test
    void carriesOldAndNewWordingForChangedTitleAndText() {
        var before = spec(1, "w", List.of(req("R-1", "Login", "Alt.", List.of(), List.of())), List.of());
        var after = spec(2, "w", List.of(req("R-1", "Anmeldung", "Neu.", List.of(), List.of())), List.of());
        var change = SpecComparison.between(before, after).changedRequirements().get(0);
        assertThat(change.textChanges()).containsExactly(
                new SpecComparison.TextChange("TITLE", "Login", "Anmeldung"),
                new SpecComparison.TextChange("TEXT", "Alt.", "Neu."));
    }

    @Test
    void whitespaceOnlyEditsAreNotChanges() {
        var before = spec(1, "Warum", List.of(req("R-1", "Login", "Text", List.of(), List.of())), List.of("Annahme eins lang genug."));
        var after = spec(2, "Warum ", List.of(req("R-1", "Login", "Text  ", List.of(), List.of())), List.of(" Annahme eins lang genug."));
        var c = SpecComparison.between(before, after);
        assertThat(c.purposeChanged()).isFalse();
        assertThat(c.changedRequirements()).isEmpty();
        assertThat(c.addedAssumptions()).isEmpty();
        assertThat(c.removedAssumptions()).isEmpty();
    }

    @Test
    void reportsPurposeAndAssumptionChanges() {
        var before = spec(1, "alt", List.of(), List.of("Der Nutzer ist angemeldet."));
        var after = spec(2, "neu", List.of(), List.of("Der Nutzer hat ein Abo."));
        var c = SpecComparison.between(before, after);
        assertThat(c.purposeChanged()).isTrue();
        assertThat(c.addedAssumptions()).containsExactly("Der Nutzer hat ein Abo.");
        assertThat(c.removedAssumptions()).containsExactly("Der Nutzer ist angemeldet.");
    }

    @Test
    void keylessRequirementsAreMatchedByTitle() {
        var before = spec(1, "w", List.of(req(null, "Export", "alt", List.of(), List.of())), List.of());
        var after = spec(2, "w", List.of(req(null, "Export", "neu", List.of(), List.of())), List.of());
        var c = SpecComparison.between(before, after);
        assertThat(c.addedRequirements()).isEmpty();
        assertThat(c.removedRequirements()).isEmpty();
        assertThat(c.changedRequirements()).hasSize(1);
    }
}
