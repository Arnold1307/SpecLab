package de.acme.speclab.spec;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.ApiTokenService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** API tokens reach the spec export and MCP only; the ordinary spec routes stay closed to them. */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpecTokenScopeTest {
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApiTokenService tokens;

    UUID vid;

    @BeforeEach
    void prepare() {
        vid = jdbc.sql("SELECT sv.id FROM spec_version sv JOIN work_item w ON sv.work_item_id = w.id"
                + " WHERE w.key = 'PROJ-365' AND sv.version_no = 1").query(UUID.class).single();
    }

    @Test
    void exportTokenCannotReadSpecThroughApi() throws Exception {
        String token = tokens.createToken("Export", "tom", DEFAULT_PROJECT, Set.of("spec:export"), null).rawToken();
        mvc.perform(get("/api/specs/" + vid).header("Authorization", "Bearer " + token))
           .andExpect(status().isForbidden());
    }

    @Test
    void exportTokenCannotReadQuestionsThroughApi() throws Exception {
        String token = tokens.createToken("Export", "tom", DEFAULT_PROJECT, Set.of("spec:export"), null).rawToken();
        mvc.perform(get("/api/specs/" + vid + "/questions").header("Authorization", "Bearer " + token))
           .andExpect(status().isForbidden());
    }

    @Test
    void workflowReadTokenCannotReadSpecThroughApi() throws Exception {
        String token = tokens.createToken("Lesen", "tom", DEFAULT_PROJECT, Set.of("workflow:read"), null).rawToken();
        mvc.perform(get("/api/specs/" + vid).header("Authorization", "Bearer " + token))
           .andExpect(status().isForbidden());
    }
}
