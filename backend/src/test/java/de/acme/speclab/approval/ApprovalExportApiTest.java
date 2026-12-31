package de.acme.speclab.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

// Mutates the shared seed (PROJ-365). Closing the context lets later classes start on a fresh database.
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ApprovalExportApiTest {
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApiTokenService tokens;

    UUID vid;
    String rawToken;

    /** Seed-Version PROJ-365 v1 mit zwei Gate-1-Freigaben (Lena als RE, Tom als DEV) und einem Token mit spec:export. */
    @BeforeEach
    void prepare() {
        vid = jdbc.sql("SELECT sv.id FROM spec_version sv JOIN work_item w ON sv.work_item_id = w.id"
                        + " WHERE w.key = 'PROJ-365' AND sv.version_no = 1").query(UUID.class).single();
        jdbc.sql("UPDATE spec_version SET status = 'APPROVED' WHERE id = :v").param("v", vid).update();
        jdbc.sql("DELETE FROM gate1_approval WHERE spec_version_id = :v").param("v", vid).update();
        insertApproval("lena", "RE", "2026-12-01T09:00:00Z");
        insertApproval("tom", "DEV", "2026-12-01T10:30:00Z");
        rawToken = tokens.createToken("Freigabe-Export-Test", "tom", DEFAULT_PROJECT, Set.of("spec:export"), null)
                .rawToken();
    }

    @Test
    void approvalsCarryRequirementVersionApproverAndTime() throws Exception {
        mvc.perform(get("/api/export/specs/" + vid + "/approvals").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].ref").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("PROJ-365"))))
                .andExpect(jsonPath("$[*].version").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(1))))
                .andExpect(jsonPath("$[*].by", org.hamcrest.Matchers.containsInAnyOrder("Lena", "Tom")))
                .andExpect(jsonPath("$[*].at", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.notNullValue())));
    }

    @Test
    void draftVersionDoesNotLeakItsApprovals() throws Exception {
        jdbc.sql("UPDATE spec_version SET status = 'DRAFT' WHERE id = :v").param("v", vid).update();
        mvc.perform(get("/api/export/specs/" + vid + "/approvals").header("Authorization", "Bearer " + rawToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void withoutTokenThereIsNoAnswer() throws Exception {
        mvc.perform(get("/api/export/specs/" + vid + "/approvals"))
                .andExpect(status().is4xxClientError());
    }

    private void insertApproval(String persona, String role, String at) {
        jdbc.sql("INSERT INTO gate1_approval(id, spec_version_id, role, persona_id, approved_at, comment, version)"
                        + " VALUES (gen_random_uuid(), :v, :role, :persona, CAST(:at AS timestamptz), '', 0)")
                .param("v", vid).param("role", role).param("persona", persona).param("at", at).update();
    }
}
