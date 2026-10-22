package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.DomainRuleViolation;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(TestcontainersConfig.class)
@Transactional
class TicketPlanServiceTest {
    @Autowired TicketPlanService plans;
    @Autowired JdbcClient jdbc;

    UUID workItemId;
    UUID approved;
    final UUID keyLogin = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    final UUID keyLogout = UUID.fromString("00000000-0000-0000-0000-00000000a002");

    /** Version 2 (APPROVED, aktuell) mit zwei Anforderungen; Version 1 der Seed wird SUPERSEDED. */
    @BeforeEach
    void prepare() {
        workItemId = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        jdbc.sql("DELETE FROM requirement_ticket WHERE work_item_id = :w").param("w", workItemId).update();
        jdbc.sql("DELETE FROM spec_version WHERE work_item_id = :w AND version_no = 2").param("w", workItemId).update();
        jdbc.sql("UPDATE spec_version SET status = 'SUPERSEDED' WHERE work_item_id = :w AND version_no = 1")
                .param("w", workItemId).update();
        approved = UUID.randomUUID();
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                        + " VALUES (:id, :w, 2, 'APPROVED', 'Warum', 'Was', now())")
                .param("id", approved).param("w", workItemId).update();
        requirement(keyLogin, "Login", "Der Benutzer meldet sich an.", "[]");
        requirement(keyLogout, "Logout", "Der Benutzer meldet sich ab.", "[\"" + keyLogin + "\"]");
    }

    @Test
    void previewCreatesOneItemPerRequirement() {
        var plan = plans.preview(approved);
        assertThat(plan.items()).hasSize(2);
        assertThat(plan.items()).allMatch(i -> i.action() == TicketAction.CREATE);
    }

    @Test
    void blockedByIsTitleOfBlockerAndBlockerComesFirst() {
        var plan = plans.preview(approved);
        assertThat(plan.items().get(0).requirementKey()).isEqualTo(keyLogin.toString());
        var logout = plan.items().get(1);
        assertThat(logout.blockedBy()).containsExactly("Login");
    }

    @Test
    void unchangedAfterCreationIsUnchanged() {
        mapping(keyLogin, "Login", "Der Benutzer meldet sich an.", List.of(), List.of(), "CREATED", "PROJ-1");
        mapping(keyLogout, "Logout", "Der Benutzer meldet sich ab.", List.of(), List.of("Login"), "CREATED", "PROJ-2");
        assertThat(plans.preview(approved).items()).allMatch(i -> i.action() == TicketAction.UNCHANGED);
    }

    @Test
    void changedTextGivesUpdate() {
        mapping(keyLogin, "Login", "Alter Text.", List.of(), List.of(), "CREATED", "PROJ-1");
        mapping(keyLogout, "Logout", "Der Benutzer meldet sich ab.", List.of(), List.of("Login"), "CREATED", "PROJ-2");
        var login = plans.preview(approved).items().get(0);
        assertThat(login.action()).isEqualTo(TicketAction.UPDATE);
        assertThat(login.ticketKey()).isEqualTo("PROJ-1");
    }

    @Test
    void addedDependencyGivesUpdate() {
        mapping(keyLogin, "Login", "Der Benutzer meldet sich an.", List.of(), List.of(), "CREATED", "PROJ-1");
        mapping(keyLogout, "Logout", "Der Benutzer meldet sich ab.", List.of(), List.of(), "CREATED", "PROJ-2");
        var logout = plans.preview(approved).items().get(1);
        assertThat(logout.action()).isEqualTo(TicketAction.UPDATE);
        assertThat(logout.ticketKey()).isEqualTo("PROJ-2");
    }

    @Test
    void removedRequirementGivesClose() {
        UUID removed = UUID.fromString("00000000-0000-0000-0000-00000000a009");
        mapping(removed, "Alt", "Entfernt.", List.of(), List.of(), "CREATED", "PROJ-9");
        var closing = plans.preview(approved).items().stream()
                .filter(i -> i.action() == TicketAction.CLOSE).findFirst().orElseThrow();
        assertThat(closing.ticketKey()).isEqualTo("PROJ-9");
    }

    @Test
    void unknownDependencyIsRejected() {
        jdbc.sql("UPDATE requirement SET depends_on = '[\"00000000-0000-0000-0000-00000000ffff\"]'::jsonb"
                + " WHERE requirement_key = :k").param("k", keyLogin).update();
        assertThatThrownBy(() -> plans.preview(approved)).isInstanceOf(DomainRuleViolation.class);
    }

    @Test
    void cycleIsRejected() {
        jdbc.sql("UPDATE requirement SET depends_on = ('[\"" + keyLogout + "\"]')::jsonb WHERE requirement_key = :k")
                .param("k", keyLogin).update();
        assertThatThrownBy(() -> plans.preview(approved))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Zirkuläre");
    }

    @Test
    void previewRequiresApprovedCurrentVersion() {
        jdbc.sql("UPDATE spec_version SET status = 'DRAFT' WHERE id = :v").param("v", approved).update();
        assertThatThrownBy(() -> plans.preview(approved)).isInstanceOf(DomainRuleViolation.class);
    }

    private void requirement(UUID key, String title, String text, String dependsOnJson) {
        jdbc.sql("INSERT INTO requirement(id, spec_version_id, capability, title, text, seq, requirement_key, depends_on)"
                        + " VALUES (gen_random_uuid(), :v, 'core', :t, :x, :s, :k, CAST(:d AS jsonb))")
                .param("v", approved).param("t", title).param("x", text)
                .param("s", title.equals("Login") ? 1 : 2).param("k", key).param("d", dependsOnJson).update();
    }

    private void mapping(UUID key, String title, String text, List<String> scenarios, List<String> blockedBy, String state,
                         String ticketKey) {
        jdbc.sql("INSERT INTO requirement_ticket(requirement_key, work_item_id, ticket_key, marker, state, content_hash,"
                        + " title, last_spec_version_id, updated_at)"
                        + " VALUES (:k, :w, :tk, :m, :s, :h, :t, :v, now())")
                .param("k", key).param("w", workItemId).param("tk", ticketKey).param("m", "speclab:" + key)
                .param("s", state).param("h", TicketPlanService.contentHash(title, text, scenarios, blockedBy))
                .param("t", title).param("v", approved).update();
    }
}
