package de.acme.speclab.retro.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.TestcontainersConfig;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
class RetroTrailBuilderTest {
    static final String REF = "^(workshop|decision|spec|review|gate1|question|stage|external):[0-9a-f-]{36}$";

    @Autowired JdbcClient jdbc;
    @Autowired RetroTrailBuilder builder;

    UUID w;
    UUID session;
    UUID v1 = UUID.randomUUID();
    UUID v2 = UUID.randomUUID();
    Instant base = Instant.now().minus(30, ChronoUnit.DAYS);

    @BeforeEach
    void prepare() {
        w = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        cleanUp();
        session = jdbc.sql("SELECT id FROM workshop_session WHERE work_item_id = :w").param("w", w)
                .query(UUID.class).optional().orElseGet(() -> {
                    UUID s = UUID.randomUUID();
                    jdbc.sql("INSERT INTO workshop_session(id, work_item_id, step, started_at)"
                            + " VALUES (:id, :w, 'UNDERSTAND', now())").param("id", s).param("w", w).update();
                    return s;
                });
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM spec_version WHERE work_item_id = :w AND version_no >= 90").param("w", w).update();
        jdbc.sql("DELETE FROM stage_transition WHERE reason = 'trail-test'").update();
        jdbc.sql("DELETE FROM decision WHERE topic = 'trail-test'").update();
        jdbc.sql("DELETE FROM workshop_message WHERE seq >= 9000").update();
    }

    private void message(int seq, String content, Instant at) {
        jdbc.sql("INSERT INTO workshop_message(id, session_id, seq, step, sender, content, created_at)"
                + " VALUES (:id, :s, :seq, 'UNDERSTAND', 'AI', :c, :at)")
                .param("id", UUID.randomUUID()).param("s", session).param("seq", seq).param("c", content)
                .param("at", java.sql.Timestamp.from(at)).update();
    }

    private void version(UUID id, int no, String why, Instant at) {
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                + " VALUES (:id, :w, :no, 'DRAFT', :why, 'Was', :at)")
                .param("id", id).param("w", w).param("no", no).param("why", why)
                .param("at", java.sql.Timestamp.from(at)).update();
    }

    private void oneOfEachKind() {
        message(9001, "Frage der KI", base);
        jdbc.sql("INSERT INTO decision(id, session_id, topic, text, status, created_at, updated_at)"
                + " VALUES (:id, :s, 'trail-test', 'Entscheid', 'DECIDED', :at, :at)")
                .param("id", UUID.randomUUID()).param("s", session)
                .param("at", java.sql.Timestamp.from(base.plusSeconds(10))).update();
        version(v1, 91, "Warum", base.plusSeconds(20));
        version(v2, 92, "Warum anders", base.plusSeconds(30));
        jdbc.sql("INSERT INTO review_comment(id, spec_version_id, persona_id, anchor_type, text, created_at)"
                + " VALUES (:id, :v, 'lena', 'GENERAL', 'Kommentar', :at)")
                .param("id", UUID.randomUUID()).param("v", v1)
                .param("at", java.sql.Timestamp.from(base.plusSeconds(40))).update();
        jdbc.sql("INSERT INTO gate1_approval(id, spec_version_id, role, persona_id, approved_at, comment)"
                + " VALUES (:id, :v, 'RE', 'lena', :at, 'ok')")
                .param("id", UUID.randomUUID()).param("v", v1)
                .param("at", java.sql.Timestamp.from(base.plusSeconds(50))).update();
        jdbc.sql("INSERT INTO spec_question(id, spec_version_id, text, asked_by, status, created_at)"
                + " VALUES (:id, :v, 'Rundung?', 'tom', 'OPEN', :at)")
                .param("id", UUID.randomUUID()).param("v", v2)
                .param("at", java.sql.Timestamp.from(base.plusSeconds(60))).update();
        jdbc.sql("INSERT INTO stage_transition(id, work_item_id, from_stage, to_stage, reason, at)"
                + " VALUES (:id, :w, 'DRAFT', 'APPROVAL', 'trail-test', :at)")
                .param("id", UUID.randomUUID()).param("w", w)
                .param("at", java.sql.Timestamp.from(base.plusSeconds(70))).update();
    }

    @Test
    void trailContainsAllKindsWithValidRefs() {
        oneOfEachKind();
        var trail = builder.build(w, List.of(new NoteInput(UUID.randomUUID(), "Kunde meldet Rundungsfehler",
                "Support-Mail", base.plusSeconds(80))), 100_000);
        Set<String> kinds = trail.stream().map(TrailEvent::kind).collect(Collectors.toSet());
        assertThat(kinds).contains("workshop", "decision", "spec", "review", "gate1", "question", "stage",
                "external");
        assertThat(trail).allSatisfy(e -> assertThat(e.ref()).matches(REF));
        var question = trail.stream().filter(e -> e.kind().equals("question")).findFirst().orElseThrow();
        assertThat(question.label()).startsWith("Rückfrage vom ").endsWith(" von Tom");
        assertThat(question.content()).contains("Rundung?");
        var v2Event = trail.stream().filter(e -> e.label().equals("Spec v92")).findFirst().orElseThrow();
        assertThat(v2Event.content()).contains("- ").contains("+ ");
        assertThat(trail.stream().filter(e -> e.kind().equals("external")).findFirst().orElseThrow().label())
                .isEqualTo("Externe Rückmeldung 1");
    }

    @Test
    void trailIsChronological() {
        oneOfEachKind();
        var trail = builder.build(w, List.of(), 100_000);
        assertThat(trail).extracting(TrailEvent::at).isSortedAccordingTo(Comparator.naturalOrder());
    }

    @Test
    void changesRequestedVersionSurvivesTruncation() {
        for (int i = 0; i < 6; i++) message(9200 + i, "y".repeat(900), base.plusSeconds(i));
        version(v1, 91, "Warum", base.plusSeconds(20));
        version(v2, 92, "z".repeat(3000), base.plusSeconds(30));
        jdbc.sql("UPDATE spec_version SET changes_requested = true WHERE id = :id").param("id", v2).update();
        var trail = builder.build(w, List.of(), 2_000);
        var cr = trail.stream().filter(e -> e.ref().equals("spec:" + v2)).findFirst().orElseThrow();
        assertThat(cr.content()).startsWith("Version 92").contains("Änderungen verlangt");
        assertThat(trail.stream().filter(e -> e.kind().equals("workshop")).count()).isLessThan(6);
    }

    @Test
    void questionsSurviveTruncation() {
        String longText = "x".repeat(900);
        for (int i = 0; i < 6; i++) message(9100 + i, longText, base.plusSeconds(i));
        jdbc.sql("INSERT INTO spec_question(id, spec_version_id, text, asked_by, status, created_at)"
                + " SELECT :id, id, 'Rundung?', 'tom', 'OPEN', now() FROM spec_version"
                + " WHERE work_item_id = :w ORDER BY version_no DESC LIMIT 1")
                .param("id", UUID.randomUUID()).param("w", w).update();
        var note = new NoteInput(UUID.randomUUID(), "Externe Notiz", null, Instant.now());
        var trail = builder.build(w, List.of(note), 2_000);
        assertThat(trail).anyMatch(e -> e.kind().equals("question"));
        assertThat(trail).anyMatch(e -> e.kind().equals("external"));
        var workshopRefs = trail.stream().filter(e -> e.kind().equals("workshop")).toList();
        assertThat(workshopRefs.size()).isLessThan(6);
        jdbc.sql("DELETE FROM spec_question WHERE text = 'Rundung?'").update();
    }
}
