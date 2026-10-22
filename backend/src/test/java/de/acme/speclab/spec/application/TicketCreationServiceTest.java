package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.DomainRuleViolation;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class TicketCreationServiceTest {
    @Autowired TicketCreationService creation;
    @Autowired JdbcClient jdbc;

    UUID workItemId;
    UUID approved;
    final UUID keyLogin = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    final UUID keyLogout = UUID.fromString("00000000-0000-0000-0000-00000000b002");

    /** Version 2 (APPROVED, aktuell) mit Login und Logout (Logout hängt an Login). */
    @BeforeEach
    void prepare() {
        workItemId = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        jdbc.sql("DELETE FROM requirement_ticket WHERE work_item_id = :w").param("w", workItemId).update();
        jdbc.sql("DELETE FROM local_ticket WHERE description LIKE '%speclab:%'").update();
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
    void withoutConfirmNoTicketIsCreated() {
        int before = speclabTickets();
        assertThatThrownBy(() -> creation.confirm(approved, false)).isInstanceOf(DomainRuleViolation.class);
        assertThat(speclabTickets()).isEqualTo(before);
    }

    @Test
    void confirmCreatesOneTicketPerRequirement() {
        creation.confirm(approved, true);
        assertThat(speclabTickets()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM requirement_ticket WHERE state = 'CREATED' AND work_item_id = :w")
                .param("w", workItemId).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void secondRunCreatesNoDuplicates() {
        creation.confirm(approved, true);
        creation.confirm(approved, true);
        assertThat(speclabTickets()).isEqualTo(2);
    }

    @Test
    void concurrentConfirmsLeaveOneTicketPerRequirement() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Callable<Void> run = () -> {
                start.await();
                creation.confirm(approved, true);
                return null;
            };
            List<Future<Void>> runs = List.of(pool.submit(run), pool.submit(run));
            start.countDown();
            for (Future<Void> f : runs) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }
        assertThat(speclabTickets()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM requirement_ticket WHERE state = 'CREATED' AND work_item_id = :w")
                .param("w", workItemId).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void pendingRowWithExistingMarkerReusesTicket() {
        jdbc.sql("INSERT INTO requirement_ticket(requirement_key, work_item_id, ticket_key, marker, state, content_hash,"
                        + " title, last_spec_version_id, updated_at)"
                        + " VALUES (:k, :w, NULL, :m, 'PENDING', 'x', 'Login', :v, now())")
                .param("k", keyLogin).param("w", workItemId).param("m", "speclab:" + keyLogin)
                .param("v", approved).update();
        jdbc.sql("INSERT INTO local_ticket(key, title, type, priority, status, description, linked, module_hint)"
                        + " VALUES ('PROJ-801', 'Login', 'Story', 'MEDIUM', 'To Do', :d, false, NULL)")
                .param("d", "speclab:" + keyLogin).update();
        creation.confirm(approved, true);
        assertThat(speclabTickets()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT ticket_key FROM requirement_ticket WHERE requirement_key = :k")
                .param("k", keyLogin).query(String.class).single()).isEqualTo("PROJ-801");
    }

    @Test
    void blockedByAppearsInDescription() {
        creation.confirm(approved, true);
        String description = jdbc.sql("SELECT description FROM local_ticket WHERE description LIKE :m")
                .param("m", "%speclab:" + keyLogout + "%").query(String.class).single();
        assertThat(description).contains("Blockiert durch: Login");
    }

    @Test
    void ticketTitleIsSingleLine() {
        jdbc.sql("UPDATE requirement SET title = E'Login\\nmit SSO' WHERE requirement_key = :k").param("k", keyLogin).update();
        creation.confirm(approved, true);
        String title = jdbc.sql("SELECT title FROM local_ticket WHERE description LIKE :m")
                .param("m", "%speclab:" + keyLogin + "%").query(String.class).single();
        assertThat(title).isEqualTo("Login mit SSO");
    }

    @Test
    void closeSetsTicketDone() {
        UUID removed = UUID.fromString("00000000-0000-0000-0000-00000000b009");
        jdbc.sql("INSERT INTO local_ticket(key, title, type, priority, status, description, linked, module_hint)"
                        + " VALUES ('PROJ-901', 'Alt', 'Story', 'LOW', 'To Do', 'alt', false, NULL)").update();
        jdbc.sql("INSERT INTO requirement_ticket(requirement_key, work_item_id, ticket_key, marker, state, content_hash,"
                        + " title, last_spec_version_id, updated_at)"
                        + " VALUES (:k, :w, 'PROJ-901', :m, 'CREATED', 'x', 'Alt', :v, now())")
                .param("k", removed).param("w", workItemId).param("m", "speclab:" + removed).param("v", approved).update();
        creation.confirm(approved, true);
        assertThat(jdbc.sql("SELECT status FROM local_ticket WHERE key = 'PROJ-901'").query(String.class).single())
                .isEqualTo("Done");
    }

    @Test
    void updatedTicketNamesNewVersion() {
        creation.confirm(approved, true);
        jdbc.sql("UPDATE requirement SET text = 'Geänderter Text.' WHERE requirement_key = :k").param("k", keyLogin).update();
        creation.confirm(approved, true);
        String description = jdbc.sql("SELECT description FROM local_ticket WHERE description LIKE :m")
                .param("m", "%speclab:" + keyLogin + "%").query(String.class).single();
        assertThat(description).contains("Geänderter Text.").contains("Aktualisiert mit Spec v2");
    }

    @Test
    void reappearingRequirementReopensItsClosedTicket() {
        creation.confirm(approved, true);
        jdbc.sql("DELETE FROM requirement WHERE requirement_key = :k").param("k", keyLogout).update();
        creation.confirm(approved, true);
        String ticket = jdbc.sql("SELECT ticket_key FROM requirement_ticket WHERE requirement_key = :k")
                .param("k", keyLogout).query(String.class).single();
        assertThat(jdbc.sql("SELECT status FROM local_ticket WHERE key = :t").param("t", ticket).query(String.class).single())
                .isEqualTo("Done");
        requirement(keyLogout, "Logout", "Der Benutzer meldet sich ab.", "[\"" + keyLogin + "\"]");
        creation.confirm(approved, true);
        assertThat(jdbc.sql("SELECT status FROM local_ticket WHERE key = :t").param("t", ticket).query(String.class).single())
                .isEqualTo("To Do");
        assertThat(jdbc.sql("SELECT state FROM requirement_ticket WHERE requirement_key = :k")
                .param("k", keyLogout).query(String.class).single()).isEqualTo("CREATED");
    }

    private int speclabTickets() {
        return jdbc.sql("SELECT count(*) FROM local_ticket WHERE description LIKE '%speclab:%'").query(Integer.class).single();
    }

    private void requirement(UUID key, String title, String text, String dependsOnJson) {
        jdbc.sql("INSERT INTO requirement(id, spec_version_id, capability, title, text, seq, requirement_key, depends_on)"
                        + " VALUES (gen_random_uuid(), :v, 'core', :t, :x, :s, :k, CAST(:d AS jsonb))")
                .param("v", approved).param("t", title).param("x", text)
                .param("s", title.equals("Login") ? 1 : 2).param("k", key).param("d", dependsOnJson).update();
    }
}
