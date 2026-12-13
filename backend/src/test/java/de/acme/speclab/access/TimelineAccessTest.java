package de.acme.speclab.access;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Zeitachse eines Work Items ist interne Projektinformation. Eine Persona ohne Mitgliedschaft im
 * Projekt darf sie nicht lesen (nicht gefunden oder verboten). Mitglieder und Org-Admins behalten Zugriff.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class TimelineAccessTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired jakarta.persistence.EntityManager entityManager;

    private void legeWorkItemAn() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/work-items/from-ticket")
                        .with(AsPersona.as("lena")).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"ticketKey\":\"PROJ-347\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());
    }

    @Test
    void fremdeProjektPersonaKannZeitachseNichtLesen() throws Exception {
        legeWorkItemAn();
        UUID fremdesProjekt = UUID.randomUUID();
        db.sql("INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at) "
                        + "VALUES (:id, 'FREMD', 'Fremdes Projekt', '', 'standard-approval', false, now(), now())")
                .param("id", fremdesProjekt).update();
        db.sql("UPDATE work_item SET project_id = :p WHERE key = 'PROJ-347'")
                .param("p", fremdesProjekt).update();
        // Das Work Item liegt nach dem Anlegen im Persistenzkontext; das SQL-Update umgeht ihn. Leeren, damit der Service den neuen Projektbezug liest.
        entityManager.flush();
        entityManager.clear();

        int status = mvc.perform(get("/api/work-items/PROJ-347/timeline").with(AsPersona.as("tom")))
                .andReturn().getResponse().getStatus();

        assertThat(status).isIn(403, 404);
    }

    @Test
    void mitgliedKannZeitachseLesen() throws Exception {
        legeWorkItemAn();
        mvc.perform(get("/api/work-items/PROJ-347/timeline").with(AsPersona.as("tom")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }
}
