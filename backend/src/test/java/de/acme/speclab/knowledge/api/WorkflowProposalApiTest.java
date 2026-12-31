package de.acme.speclab.knowledge.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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

/** Grill-based knowledge proposals for a work item: role gate, anti-enumeration and no partial writes. */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class WorkflowProposalApiTest {
    static final String URL = "/api/work-items/PROJ-365/knowledge-proposals";
    static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void prepare() {
        cleanUp();
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM knowledge_source WHERE origin_work_item_id = (SELECT id FROM work_item WHERE key = 'PROJ-365')")
                .update();
        jdbc.sql("DELETE FROM project_membership WHERE persona_id IN ('sara','paul') AND project_id = :p")
                .param("p", PROJECT).update();
        jdbc.sql("INSERT INTO project_membership(id, project_id, persona_id, roles, source, created_at) VALUES"
                + " (gen_random_uuid(), :p, 'sara', 'VIEWER', 'MANUAL', now()),"
                + " (gen_random_uuid(), :p, 'paul', 'DEV', 'MANUAL', now())")
                .param("p", PROJECT).update();
    }

    @Test
    void viewerCannotGenerateProposals() throws Exception {
        mvc.perform(post(URL).with(AsPersona.as("sara")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isForbidden());
    }

    @Test
    void nonMemberGetsNotFound() throws Exception {
        jdbc.sql("DELETE FROM project_membership WHERE persona_id = 'paul' AND project_id = :p")
                .param("p", PROJECT).update();
        mvc.perform(post(URL).with(AsPersona.as("paul")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isNotFound());
    }

    @Test
    void anonymousCallIsRejected() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().is4xxClientError());
    }

    @Test
    void unusableModelAnswerIsRejectedAndNothingIsSaved() throws Exception {
        // The scripted gateway answers a GRILL call with questions, not a proposal draft. The service must
        // reject that as a domain rule (409), never as a server error, and must not persist anything.
        mvc.perform(post(URL).with(AsPersona.as("tom")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isConflict());

        Integer saved = jdbc.sql("SELECT count(*) FROM knowledge_source WHERE origin_work_item_id ="
                + " (SELECT id FROM work_item WHERE key = 'PROJ-365')").query(Integer.class).single();
        org.assertj.core.api.Assertions.assertThat(saved).isZero();
    }
}
