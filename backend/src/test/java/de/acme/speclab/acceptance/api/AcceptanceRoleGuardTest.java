package de.acme.speclab.acceptance.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Die Abnahme-Rolle ist eine Behauptung des Clients. Sie wird nur gewährt, wenn die angemeldete Person
 * sie im Projekt des Items tatsächlich hat. Tom ist in der Test-Seed-Daten keine QA-Person.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class AcceptanceRoleGuardTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;

    private UUID anySpecId() {
        return db.sql("SELECT id FROM spec_version ORDER BY created_at LIMIT 1").query(UUID.class).single();
    }

    @Test
    void persona_without_the_qa_project_role_cannot_accept_as_qa() throws Exception {
        mvc.perform(post("/api/specs/" + anySpecId() + "/acceptance/accept").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"QA\",\"comment\":\"ok\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void only_qa_and_re_can_be_used_as_acceptance_role() throws Exception {
        mvc.perform(post("/api/specs/" + anySpecId() + "/acceptance/accept").with(AsPersona.as("tom"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"PO\",\"comment\":\"ok\"}"))
                .andExpect(status().isConflict());
    }
}
