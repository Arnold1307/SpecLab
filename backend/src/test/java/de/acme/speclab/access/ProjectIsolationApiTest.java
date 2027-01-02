package de.acme.speclab.access;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.identity.application.ApiTokenService;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Projekttrennung über alle Wege zu einem Feature: Wer nicht Mitglied ist, bekommt 404. VIEWER lesen nur.
 * Ein API-Token reicht nur so weit wie sein Projekt und seine Scopes, auch wenn die Person mehr darf.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class ProjectIsolationApiTest {

    private static final UUID DEFAULT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String KEY = "PROJ-365";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired EntityManager em;
    @Autowired ApiTokenService tokens;

    /** Sammelt alle Abweichungen, damit ein Lauf jeden offenen Weg nennt. */
    private final SoftAssertions soft = new SoftAssertions();
    private final UUID foreign = UUID.randomUUID();
    private UUID item;
    private UUID spec;
    private String workshop;
    private UUID comment;
    private UUID question;

    private record Call(HttpMethod method, String path, String body) {}

    @BeforeEach
    void setUp() throws Exception {
        item = db.sql("SELECT id FROM work_item WHERE key = :k").param("k", KEY).query(UUID.class).single();
        spec = db.sql("SELECT id FROM spec_version WHERE work_item_id = :i ORDER BY version_no DESC LIMIT 1")
                .param("i", item).query(UUID.class).single();
        workshop = com.jayway.jsonpath.JsonPath.read(
                mvc.perform(request(HttpMethod.POST, "/api/work-items/" + KEY + "/workshop").with(AsPersona.as("lena")))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.id");
        em.flush();
        comment = UUID.randomUUID();
        db.sql("INSERT INTO review_comment (id, spec_version_id, persona_id, anchor_type, text, resolved, created_at)"
                + " VALUES (:id, :v, 'lena', 'GENERAL', 'Hinweis', false, now())").param("id", comment).param("v", spec).update();
        question = UUID.randomUUID();
        db.sql("INSERT INTO spec_question (id, spec_version_id, text, asked_by, status, created_at)"
                + " VALUES (:id, :v, 'Frage?', 'tom', 'OPEN', now())").param("id", question).param("v", spec).update();
        db.sql("INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at)"
                + " VALUES (:id, 'FREMD', 'Fremd', '', 'standard-approval', false, now(), now())").param("id", foreign).update();
    }

    @AfterEach
    void alleAbweichungenMelden() { soft.assertAll(); }

    private List<Call> reads() {
        return List.of(
                new Call(HttpMethod.GET, "/api/work-items/" + KEY, null),
                new Call(HttpMethod.GET, "/api/workshops/" + workshop, null),
                new Call(HttpMethod.GET, "/api/specs/" + spec + "/review", null),
                new Call(HttpMethod.GET, "/api/specs/" + spec + "/questions", null),
                new Call(HttpMethod.GET, "/api/specs/" + spec + "/gate1-approvals", null),
                new Call(HttpMethod.GET, "/api/specs/" + spec + "/archive/changelog", null));
    }

    private List<Call> writes() {
        return List.of(
                new Call(HttpMethod.POST, "/api/workshops/" + workshop + "/next", "{}"),
                new Call(HttpMethod.POST, "/api/workshops/" + workshop + "/answers",
                        "{\"questionId\":\"" + UUID.randomUUID() + "\",\"text\":\"x\"}"),
                new Call(HttpMethod.POST, "/api/workshops/" + workshop + "/step", "{\"step\":\"CHALLENGE\"}"),
                new Call(HttpMethod.PATCH, "/api/workshops/" + workshop + "/decisions/" + UUID.randomUUID(), "{\"text\":\"x\"}"),
                new Call(HttpMethod.POST, "/api/specs/" + spec + "/comments", "{\"text\":\"x\"}"),
                new Call(HttpMethod.PATCH, "/api/comments/" + comment + "/resolve", null),
                new Call(HttpMethod.POST, "/api/specs/" + spec + "/questions", "{\"text\":\"x\"}"),
                new Call(HttpMethod.POST, "/api/spec-questions/" + question + "/answer", "{\"answer\":\"x\"}"),
                new Call(HttpMethod.POST, "/api/specs/" + spec + "/archive", "{\"summary\":\"x\"}"),
                new Call(HttpMethod.POST, "/api/features/" + KEY + "/workflow", "{\"templateKey\":\"standard-approval\"}"),
                new Call(HttpMethod.POST, "/api/workflows/jira/sync", "{\"ticketKey\":\"" + KEY + "\",\"status\":\"Done\"}"));
    }

    private int statusOf(Call call, RequestPostProcessor who) throws Exception {
        var builder = request(call.method(), call.path()).with(who);
        if (call.body() != null) builder.contentType(MediaType.APPLICATION_JSON).content(call.body());
        return mvc.perform(builder).andReturn().getResponse().getStatus();
    }

    private void moveItemToForeignProject() {
        db.sql("UPDATE work_item SET project_id = :p WHERE id = :i").param("p", foreign).param("i", item).update();
        em.flush();
        em.clear();
    }

    private void membership(UUID project, String persona, String roles) {
        db.sql("DELETE FROM project_membership WHERE project_id = :p AND persona_id = :w")
                .param("p", project).param("w", persona).update();
        db.sql("INSERT INTO project_membership (id, project_id, persona_id, roles, source, created_at)"
                        + " VALUES (gen_random_uuid(), :p, :w, :r, 'MANUAL', now())")
                .param("p", project).param("w", persona).param("r", roles).update();
        em.clear();
    }

    private RequestPostProcessor token(UUID project, String... scopes) {
        String raw = tokens.createToken("Test", "tom", project, Set.of(scopes), null).rawToken();
        return request -> {
            request.addHeader("Authorization", "Bearer " + raw);
            return request;
        };
    }

    @Test
    void wer_nicht_mitglied_ist_bekommt_404() throws Exception {
        moveItemToForeignProject();
        for (Call call : java.util.stream.Stream.concat(reads().stream(), writes().stream()).toList()) {
            soft.assertThat(statusOf(call, AsPersona.as("tom"))).as(call.toString()).isEqualTo(404);
        }
    }

    @Test
    void mitglieder_lesen_weiter() throws Exception {
        for (Call call : reads()) {
            soft.assertThat(statusOf(call, AsPersona.as("tom"))).as(call.toString()).isEqualTo(200);
        }
    }

    @Test
    void viewer_lesen_nur() throws Exception {
        membership(DEFAULT, "tom", "VIEWER");
        for (Call call : reads()) {
            soft.assertThat(statusOf(call, AsPersona.as("tom"))).as(call.toString()).isEqualTo(200);
        }
        for (Call call : writes()) {
            soft.assertThat(statusOf(call, AsPersona.as("tom"))).as(call.toString()).isEqualTo(403);
        }
    }

    @Test
    void token_sieht_nur_sein_projekt_auch_wenn_die_person_in_beiden_mitglied_ist() throws Exception {
        membership(foreign, "tom", "PROJECT_ADMIN,RE,DEV");
        RequestPostProcessor bound = token(DEFAULT, "project:read", "workflow:read", "workflow:trigger");

        for (String path : List.of("", "/members", "/mappings", "/knowledge", "/knowledge/specs", "/knowledge/proposals")) {
            soft.assertThat(statusOf(new Call(HttpMethod.GET, "/api/projects/" + foreign + path, null), bound)).as(path).isEqualTo(404);
        }
        mvc.perform(get("/api/projects").with(bound)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(DEFAULT.toString()));
        mvc.perform(get("/api/projects/" + DEFAULT + "/knowledge").with(bound)).andExpect(status().isOk());

        moveItemToForeignProject();
        for (String path : List.of("/api/work-items/" + KEY, "/api/work-items/" + KEY + "/retros")) {
            soft.assertThat(statusOf(new Call(HttpMethod.GET, path, null), bound)).as(path).isEqualTo(404);
        }
    }

    @Test
    void token_braucht_den_passenden_scope() throws Exception {
        RequestPostProcessor other = token(DEFAULT, "idea:import");
        for (String path : List.of("/api/projects", "/api/projects/" + DEFAULT, "/api/projects/" + DEFAULT + "/knowledge",
                "/api/work-items/" + KEY + "/retros")) {
            soft.assertThat(statusOf(new Call(HttpMethod.GET, path, null), other)).as(path).isEqualTo(403);
        }
    }

    @Test
    void token_verwaltet_weder_tokens_noch_projekte_noch_wissen() throws Exception {
        membership(DEFAULT, "tom", "PROJECT_ADMIN,RE,DEV");
        RequestPostProcessor full = token(DEFAULT, "project:read", "workflow:read", "workflow:trigger", "spec:read",
                "spec:write", "spec:export", "idea:import");
        for (Call call : List.of(
                new Call(HttpMethod.GET, "/api/tokens", null),
                new Call(HttpMethod.POST, "/api/tokens", "{\"name\":\"mehr\",\"scopes\":[\"spec:read\"]}"),
                new Call(HttpMethod.DELETE, "/api/tokens/" + UUID.randomUUID(), null),
                new Call(HttpMethod.POST, "/api/projects", "{\"key\":\"NEU\",\"name\":\"Neu\"}"),
                new Call(HttpMethod.POST, "/api/projects/" + DEFAULT + "/members", "{\"personaId\":\"paul\",\"roles\":[\"PO\"]}"),
                new Call(HttpMethod.DELETE, "/api/projects/" + DEFAULT + "/members/paul", null),
                new Call(HttpMethod.POST, "/api/projects/" + DEFAULT + "/mappings", "{\"idpGroup\":\"g\",\"roles\":[\"PO\"]}"),
                new Call(HttpMethod.POST, "/api/projects/" + DEFAULT + "/knowledge", "{\"title\":\"t\",\"content\":\"c\"}"),
                new Call(HttpMethod.POST, "/api/work-items/" + KEY + "/retros", "{}"),
                new Call(HttpMethod.POST, "/api/tickets", "{\"title\":\"t\",\"type\":\"Story\",\"priority\":\"LOW\"}"),
                new Call(HttpMethod.POST, "/api/workflows/templates", "{}"))) {
            soft.assertThat(statusOf(call, full)).as(call.toString()).isEqualTo(403);
        }
    }
}
