package de.acme.speclab.spec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpecQuestionApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    UUID superseded;
    UUID approved;

    /** Seed-Version 1 wird SUPERSEDED, Version 2 ist APPROVED und aktuell. */
    @BeforeEach
    void prepare() {
        UUID workItemId = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        jdbc.sql("DELETE FROM spec_version WHERE work_item_id = :w AND version_no = 2").param("w", workItemId).update();
        superseded = jdbc.sql("SELECT id FROM spec_version WHERE work_item_id = :w AND version_no = 1")
                .param("w", workItemId).query(UUID.class).single();
        jdbc.sql("UPDATE spec_version SET status = 'SUPERSEDED' WHERE id = :v").param("v", superseded).update();
        approved = UUID.randomUUID();
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                        + " VALUES (:id, :w, 2, 'APPROVED', 'Warum', 'Was', now())")
                .param("id", approved).param("w", workItemId).update();
        jdbc.sql("INSERT INTO requirement(id, spec_version_id, capability, title, text, seq, requirement_key)"
                        + " VALUES (gen_random_uuid(), :v, 'core', 'Rundung', 'Beträge werden gerundet.', 1, gen_random_uuid())")
                .param("v", approved).update();
    }

    @Test
    void devAsksQuestionOnApprovedCurrentVersion() throws Exception {
        mvc.perform(post("/api/specs/" + approved + "/questions").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Was gilt bei Rundung?\"}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("OPEN"))
           .andExpect(jsonPath("$.askedBy").value("tom"));
    }

    @Test
    void questionChangesNoApprovedContent() throws Exception {
        String before = contentOf(approved);
        mvc.perform(post("/api/specs/" + approved + "/questions").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Rundung?\"}"))
           .andExpect(status().isCreated());
        assertThat(contentOf(approved)).isEqualTo(before);
    }

    @Test
    void questionOnSupersededVersionIsRejected() throws Exception {
        mvc.perform(post("/api/specs/" + superseded + "/questions").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Alt?\"}"))
           .andExpect(status().isConflict());
    }

    @Test
    void testerCannotAskQuestion() throws Exception {
        mvc.perform(post("/api/specs/" + approved + "/questions").with(AsPersona.as("sara"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"QA?\"}"))
           .andExpect(status().isConflict());
    }

    @Test
    void blankQuestionIsRejected() throws Exception {
        mvc.perform(post("/api/specs/" + approved + "/questions").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"   \"}"))
           .andExpect(status().isConflict());
    }

    @Test
    void poAnswersOpenQuestion() throws Exception {
        String qid = askAs("tom", "Rundung?");
        mvc.perform(post("/api/spec-questions/" + qid + "/answer").with(AsPersona.as("paul"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Kaufmännisch runden.\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ANSWERED"))
           .andExpect(jsonPath("$.answeredBy").value("paul"));
    }

    @Test
    void answeringTwiceIsRejected() throws Exception {
        String qid = askAs("tom", "Rundung?");
        mvc.perform(post("/api/spec-questions/" + qid + "/answer").with(AsPersona.as("paul"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"A\"}"))
           .andExpect(status().isOk());
        mvc.perform(post("/api/spec-questions/" + qid + "/answer").with(AsPersona.as("paul"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"B\"}"))
           .andExpect(status().isConflict());
    }

    @Test
    void listsQuestionsOfVersion() throws Exception {
        askAs("tom", "Erste Frage?");
        mvc.perform(get("/api/specs/" + approved + "/questions").with(AsPersona.as("tom")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].text").value("Erste Frage?"));
    }

    private String askAs(String persona, String text) throws Exception {
        var result = mvc.perform(post("/api/specs/" + approved + "/questions").with(AsPersona.as(persona))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"" + text + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String contentOf(UUID version) {
        String status = jdbc.sql("SELECT status FROM spec_version WHERE id = :v").param("v", version).query(String.class).single();
        int requirements = jdbc.sql("SELECT count(*) FROM requirement WHERE spec_version_id = :v").param("v", version)
                .query(Integer.class).single();
        return status + "/" + requirements;
    }
}
