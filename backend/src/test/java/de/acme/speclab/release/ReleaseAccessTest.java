package de.acme.speclab.release;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import jakarta.persistence.EntityManager;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Freigabe in Produktion ist eine Entscheidung der Produktverantwortung (PO oder Projekt-Admin). Eine Persona
 * ohne diese Rolle, oder außerhalb des Projekts, darf das Work Item nicht in Produktion geben.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class ReleaseAccessTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired EntityManager entityManager;

    @Test
    void entwicklerOhneProductOwnerRolleKannNichtInProduktionFreigeben() throws Exception {
        UUID item = legeWorkItemAn();

        int status = mvc.perform(post("/api/items/" + item + "/releases/release-to-prod").with(AsPersona.as("tom")))
                .andReturn().getResponse().getStatus();

        assertThat(status).isEqualTo(403);
    }

    @Test
    void fremdeProjektPersonaKannNichtInProduktionFreigeben() throws Exception {
        UUID item = legeWorkItemAn();
        UUID fremdesProjekt = UUID.randomUUID();
        db.sql("INSERT INTO project (id, key, name, description, default_workflow_template, archived, created_at, updated_at) "
                        + "VALUES (:id, 'FREMD', 'Fremdes Projekt', '', 'standard-approval', false, now(), now())")
                .param("id", fremdesProjekt).update();
        db.sql("UPDATE work_item SET project_id = :p WHERE id = :id").param("p", fremdesProjekt).param("id", item).update();
        entityManager.flush();
        entityManager.clear();

        int status = mvc.perform(post("/api/items/" + item + "/releases/release-to-prod").with(AsPersona.as("tom")))
                .andReturn().getResponse().getStatus();

        assertThat(status).isIn(403, 404);
    }

    /** Legt über die Anwendungs-API ein Work Item (PROJ-380, Standardprojekt) an und liefert dessen ID. */
    private UUID legeWorkItemAn() throws Exception {
        String json = mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"ticketKey\":\"PROJ-380\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(new com.fasterxml.jackson.databind.ObjectMapper().readTree(json).get("id").asText());
    }
}
