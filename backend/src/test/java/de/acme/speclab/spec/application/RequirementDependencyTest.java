package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(TestcontainersConfig.class)
class RequirementDependencyTest {
    @Autowired SpecService specs;
    @Autowired JdbcClient jdbc;

    UUID workItemId;
    UUID draft;
    final UUID keyLogin = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    final UUID keyLogout = UUID.fromString("00000000-0000-0000-0000-00000000c002");
    final UUID ridLogin = UUID.fromString("00000000-0000-0000-0000-00000000c101");
    final UUID ridLogout = UUID.fromString("00000000-0000-0000-0000-00000000c102");

    /** Entwurf v9 mit zwei Anforderungen ohne Abhängigkeiten. */
    @BeforeEach
    void prepare() {
        workItemId = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        removeDraft();
        draft = UUID.randomUUID();
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                        + " VALUES (:id, :w, 9, 'DRAFT', 'Warum', 'Was', now())")
                .param("id", draft).param("w", workItemId).update();
        requirement(ridLogin, keyLogin, "Login", 1);
        requirement(ridLogout, keyLogout, "Logout", 2);
    }

    @AfterEach
    void cleanUp() {
        removeDraft();
    }

    @Test
    void dependencyOnAnotherRequirementIsStored() {
        var view = specs.setDependencies(draft, ridLogout, List.of(keyLogin));
        assertThat(reqOf(view, ridLogout).dependsOn()).containsExactly(keyLogin.toString());
        assertThat(reqOf(view, ridLogout).requirementKey()).isEqualTo(keyLogout.toString());
    }

    @Test
    void selfDependencyIsRejected() {
        assertThatThrownBy(() -> specs.setDependencies(draft, ridLogin, List.of(keyLogin)))
                .isInstanceOf(DomainRuleViolation.class);
    }

    @Test
    void unknownRequirementIsRejected() {
        assertThatThrownBy(() -> specs.setDependencies(draft, ridLogout, List.of(UUID.randomUUID())))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Unbekannte Abhängigkeit.");
    }

    @Test
    void cycleIsRejectedAndNothingIsSaved() {
        specs.setDependencies(draft, ridLogout, List.of(keyLogin));
        assertThatThrownBy(() -> specs.setDependencies(draft, ridLogin, List.of(keyLogout)))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Zirkuläre Abhängigkeit zwischen Anforderungen.");
        assertThat(jdbc.sql("SELECT depends_on::text FROM requirement WHERE id = :r").param("r", ridLogin)
                .query(String.class).single()).isEqualTo("[]");
    }

    @Test
    void longerCycleIsRejected() {
        UUID keyProfile = UUID.fromString("00000000-0000-0000-0000-00000000c003");
        UUID ridProfile = UUID.fromString("00000000-0000-0000-0000-00000000c103");
        requirement(ridProfile, keyProfile, "Profil", 3);
        specs.setDependencies(draft, ridLogout, List.of(keyLogin));
        specs.setDependencies(draft, ridProfile, List.of(keyLogout));
        assertThatThrownBy(() -> specs.setDependencies(draft, ridLogin, List.of(keyProfile)))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Zirkuläre Abhängigkeit zwischen Anforderungen.");
    }

    @Test
    void duplicatesAreStoredOnceAndEmptyListClears() {
        var view = specs.setDependencies(draft, ridLogout, List.of(keyLogin, keyLogin));
        assertThat(reqOf(view, ridLogout).dependsOn()).containsExactly(keyLogin.toString());
        view = specs.setDependencies(draft, ridLogout, List.of());
        assertThat(reqOf(view, ridLogout).dependsOn()).isEmpty();
    }

    @Test
    void requirementOfAnotherVersionIsNotFound() {
        assertThatThrownBy(() -> specs.setDependencies(draft, UUID.randomUUID(), List.of(keyLogin)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void regeneratingTheDraftKeepsKeysAndDependenciesByTitle() {
        specs.setDependencies(draft, ridLogout, List.of(keyLogin));
        var view = specs.applyDraft(workItemId, new SpecDraft("Warum", "Was", List.of(
                generated("Login"), generated("Logout"), generated("Neu")), "", List.of(), List.of()), "lena");
        var logout = view.requirements().stream().filter(r -> r.title().equals("Logout")).findFirst().orElseThrow();
        assertThat(logout.requirementKey()).isEqualTo(keyLogout.toString());
        assertThat(logout.dependsOn()).containsExactly(keyLogin.toString());
    }

    @Test
    void regeneratingDropsDependenciesOnRemovedRequirements() {
        specs.setDependencies(draft, ridLogout, List.of(keyLogin));
        var view = specs.applyDraft(workItemId, new SpecDraft("Warum", "Was", List.of(generated("Logout")),
                "", List.of(), List.of()), "lena");
        assertThat(view.requirements()).singleElement().satisfies(r -> assertThat(r.dependsOn()).isEmpty());
    }

    private static SpecDraft.RequirementDraft generated(String title) {
        return new SpecDraft.RequirementDraft("core", title, "Text.", List.of(), List.of());
    }

    @Test
    void submittedVersionCannotBeChanged() {
        jdbc.sql("UPDATE spec_version SET status = 'IN_REVIEW' WHERE id = :v").param("v", draft).update();
        assertThatThrownBy(() -> specs.setDependencies(draft, ridLogout, List.of(keyLogin)))
                .isInstanceOf(DomainRuleViolation.class);
    }

    private static SpecView.RequirementView reqOf(SpecView view, UUID rid) {
        return view.requirements().stream().filter(r -> r.id().equals(rid)).findFirst().orElseThrow();
    }

    private void requirement(UUID id, UUID key, String title, int seq) {
        jdbc.sql("INSERT INTO requirement(id, spec_version_id, capability, title, text, seq, requirement_key, depends_on)"
                        + " VALUES (:id, :v, 'core', :t, 'Text.', :s, :k, CAST('[]' AS jsonb))")
                .param("id", id).param("v", draft).param("t", title).param("s", seq).param("k", key).update();
    }

    private void removeDraft() {
        jdbc.sql("DELETE FROM requirement WHERE spec_version_id IN"
                        + " (SELECT id FROM spec_version WHERE work_item_id = :w AND version_no = 9)")
                .param("w", workItemId).update();
        jdbc.sql("DELETE FROM spec_version WHERE work_item_id = :w AND version_no = 9").param("w", workItemId).update();
    }
}
