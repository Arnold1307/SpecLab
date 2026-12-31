package de.acme.speclab.retro;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(TestcontainersConfig.class)
class TrailReadApisTest {
    @Autowired JdbcClient jdbc;
    @Autowired WorkshopDecisions workshop;
    @Autowired WorkItems workItems;
    @Autowired Reviews reviews;
    @Autowired Gate1Approvals gate1;
    @Autowired Specs specs;

    UUID w;
    UUID v1 = UUID.randomUUID();
    UUID v2 = UUID.randomUUID();

    @BeforeEach
    void prepare() {
        w = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        cleanUp();
        version(v1, 91);
        version(v2, 92);
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM spec_version WHERE work_item_id = :w AND version_no >= 90").param("w", w).update();
        jdbc.sql("DELETE FROM stage_transition WHERE reason = 'trail-test'").update();
        jdbc.sql("DELETE FROM workshop_message WHERE content = 'trail-test'").update();
    }

    private void version(UUID id, int no) {
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                + " VALUES (:id, :w, :no, 'DRAFT', 'Warum', 'Was', now())")
                .param("id", id).param("w", w).param("no", no).update();
    }

    @Test
    void transcriptCarriesMessageIds() {
        UUID session = jdbc.sql("SELECT id FROM workshop_session WHERE work_item_id = :w").param("w", w)
                .query(UUID.class).optional().orElseGet(() -> {
                    UUID s = UUID.randomUUID();
                    jdbc.sql("INSERT INTO workshop_session(id, work_item_id, step, started_at) VALUES (:id, :w, 'UNDERSTAND', now())")
                            .param("id", s).param("w", w).update();
                    return s;
                });
        UUID m = UUID.randomUUID();
        jdbc.sql("INSERT INTO workshop_message(id, session_id, seq, step, sender, content, created_at)"
                + " VALUES (:id, :s, 9999, 'UNDERSTAND', 'AI', 'trail-test', now())")
                .param("id", m).param("s", session).update();
        var last = workshop.transcript(w).stream().filter(x -> x.seq() == 9999).findFirst().orElseThrow();
        assertThat(last.id()).isEqualTo(m);
    }

    @Test
    void transitionsCarryIds() {
        UUID t = UUID.randomUUID();
        jdbc.sql("INSERT INTO stage_transition(id, work_item_id, from_stage, to_stage, reason, at)"
                + " VALUES (:id, :w, 'DRAFT', 'APPROVAL', 'trail-test', now())")
                .param("id", t).param("w", w).update();
        assertThat(workItems.transitions(w)).anyMatch(x -> t.equals(x.id()));
    }

    @Test
    void reviewCommentsAreListedPerVersion() {
        UUID c1 = UUID.randomUUID();
        comment(c1, v1, "Erster");
        comment(UUID.randomUUID(), v2, "Zweiter");
        var list = reviews.commentsFor(v1);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).id()).isEqualTo(c1);
        assertThat(list.get(0).text()).isEqualTo("Erster");
        assertThat(list.get(0).specVersionId()).isEqualTo(v1);
    }

    private void comment(UUID id, UUID version, String text) {
        jdbc.sql("INSERT INTO review_comment(id, spec_version_id, persona_id, anchor_type, text, created_at)"
                + " VALUES (:id, :v, 'lena', 'GENERAL', :t, now())")
                .param("id", id).param("v", version).param("t", text).update();
    }

    @Test
    void gate1ApprovalsAreListedWithComment() {
        UUID a = UUID.randomUUID();
        jdbc.sql("INSERT INTO gate1_approval(id, spec_version_id, role, persona_id, approved_at, comment)"
                + " VALUES (:id, :v, 'RE', 'lena', now(), 'Rundung klären')")
                .param("id", a).param("v", v1).update();
        var list = gate1.approvalsFor(v1);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).id()).isEqualTo(a);
        assertThat(list.get(0).role()).isEqualTo("RE");
        assertThat(list.get(0).comment()).isEqualTo("Rundung klären");
        assertThat(list.get(0).at()).isNotNull();
    }

    @Test
    void questionsOfCoverAllVersions() {
        UUID q2 = UUID.randomUUID();
        UUID q1 = UUID.randomUUID();
        jdbc.sql("INSERT INTO spec_question(id, spec_version_id, text, asked_by, status, created_at)"
                + " VALUES (:id, :v, 'Neu?', 'lena', 'OPEN', now())").param("id", q2).param("v", v2).update();
        jdbc.sql("INSERT INTO spec_question(id, spec_version_id, text, asked_by, status, answer, answered_by, created_at, answered_at)"
                + " VALUES (:id, :v, 'Alt?', 'tom', 'ANSWERED', 'Ja', 'lena', now() - interval '1 hour', now())")
                .param("id", q1).param("v", v1).update();
        var list = specs.questionsOf(w);
        assertThat(list).extracting("id").containsExactly(q1, q2);
        assertThat(list.get(0).answer()).isEqualTo("Ja");
        assertThat(list.get(0).specVersionId()).isEqualTo(v1);
    }
}
