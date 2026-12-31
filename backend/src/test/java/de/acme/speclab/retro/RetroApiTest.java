package de.acme.speclab.retro;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class RetroApiTest {
    static final String URL = "/api/work-items/PROJ-365/retros";
    static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void prepare() {
        cleanUp();
        approvedVersion();
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM retro").update();
        jdbc.sql("DELETE FROM knowledge_source WHERE origin_retro_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM spec_version WHERE version_no >= 90").update();
        jdbc.sql("DELETE FROM project_membership WHERE persona_id IN ('sara','paul') AND project_id = :p")
                .param("p", PROJECT).update();
        jdbc.sql("INSERT INTO project_membership(id, project_id, persona_id, roles, source, created_at) VALUES"
                + " (gen_random_uuid(), :p, 'sara', 'QA,VIEWER', 'MANUAL', now()),"
                + " (gen_random_uuid(), :p, 'paul', 'PO,VIEWER', 'MANUAL', now())")
                .param("p", PROJECT).update();
    }

    private void approvedVersion() {
        UUID w = jdbc.sql("SELECT id FROM work_item WHERE key = 'PROJ-365'").query(UUID.class).single();
        UUID v = UUID.randomUUID();
        jdbc.sql("INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, created_at)"
                + " VALUES (:id, :w, 91, 'APPROVED', 'Warum', 'Was', now() - interval '1 day')")
                .param("id", v).param("w", w).update();
        jdbc.sql("INSERT INTO spec_question(id, spec_version_id, text, asked_by, status, created_at)"
                + " VALUES (gen_random_uuid(), :v, 'Was ist ein Soft Decline?', 'tom', 'OPEN', now())")
                .param("v", v).update();
    }

    private void setRoles(String persona, String roles) {
        jdbc.sql("UPDATE project_membership SET roles = :r WHERE persona_id = :p AND project_id = :pr")
                .param("r", roles).param("p", persona).param("pr", PROJECT).update();
    }

    private String start(String persona, String body) throws Exception {
        return mvc.perform(post(URL).with(AsPersona.as(persona)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void memberStartsRetroAndGetsFindings() throws Exception {
        mvc.perform(post(URL).with(AsPersona.as("tom")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notes\":[{\"text\":\"Kundin meldet Problem\",\"source\":\"Mail\"}]}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.findings.length()").value(2))
           .andExpect(jsonPath("$.notes.length()").value(1));
    }

    @Test
    void projectAdminWithoutOtherRoleCanStartRetro() throws Exception {
        // ProjectAccess.hasAnyRole admits PROJECT_ADMIN to every role; the UI must offer the same.
        setRoles("sara", "PROJECT_ADMIN");
        mvc.perform(post(URL).with(AsPersona.as("sara")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isCreated());
    }

    @Test
    void legacyWorkflowRetroRouteIsGone() throws Exception {
        // The retro start moved to /retros; the old /retro route from the workflow proposal controller is removed.
        mvc.perform(post("/api/work-items/PROJ-365/retro").with(AsPersona.as("tom"))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isNotFound());
    }

    @Test
    void viewerCannotStartRetro() throws Exception {
        setRoles("sara", "VIEWER");
        mvc.perform(post(URL).with(AsPersona.as("sara")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isForbidden());
        mvc.perform(get(URL).with(AsPersona.as("sara"))).andExpect(status().isOk());
    }

    @Test
    void nonMemberGetsNotFound() throws Exception {
        jdbc.sql("DELETE FROM project_membership WHERE persona_id = 'paul' AND project_id = :p")
                .param("p", PROJECT).update();
        mvc.perform(post(URL).with(AsPersona.as("paul")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isNotFound());
        mvc.perform(get(URL).with(AsPersona.as("paul"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/work-items/PROJ-000/retros").with(AsPersona.as("tom")))
           .andExpect(status().isNotFound());
    }

    @Test
    void noApprovedVersionGivesConflict() throws Exception {
        jdbc.sql("DELETE FROM spec_version WHERE version_no >= 90").update();
        mvc.perform(post(URL).with(AsPersona.as("tom")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void missingCsrfIsRejected() throws Exception {
        mvc.perform(post(URL).with(user("tom")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isForbidden());
    }

    @Test
    void personaInBodyIsIgnored() throws Exception {
        mvc.perform(post(URL).with(AsPersona.as("tom")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"personaId\":\"lena\",\"notes\":[]}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.startedBy").value("tom"));
    }

    @Test
    void rejectedProposalShowsGone() throws Exception {
        String kid = JsonPath.read(start("lena", "{}"), "$.findings[0].proposal.knowledgeId");
        mvc.perform(get(URL).with(AsPersona.as("tom")))
           .andExpect(jsonPath("$[0].findings[0].proposal.state").value("OPEN"));
        mvc.perform(delete("/api/projects/" + PROJECT + "/knowledge/proposals/" + kid).with(AsPersona.as("lena")))
           .andExpect(status().isNoContent());
        mvc.perform(get(URL).with(AsPersona.as("tom")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].findings[0].proposal.state").value("GONE"));
    }

    @Test
    void listShowsNewestFirst() throws Exception {
        String first = JsonPath.read(start("tom", "{}"), "$.id");
        String second = JsonPath.read(start("tom", "{}"), "$.id");
        mvc.perform(get(URL).with(AsPersona.as("tom")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].id").value(second))
           .andExpect(jsonPath("$[1].id").value(first));
    }
}
