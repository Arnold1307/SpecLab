package de.acme.speclab.access.api;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Posteingang: Ticket in den Posteingang, dann annehmen, ablehnen oder als Duplikat markieren. Admin darf alles im Projekt. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class TriageApiTest {

    @Autowired MockMvc mvc;

    private static final String INTAKE = """
            {"title":"Export fehlt im Archiv","type":"Story","priority":"MEDIUM","description":"Bitte CSV-Export"}
            """;

    private String createIntake() throws Exception {
        String body = mvc.perform(post("/api/triage").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content(INTAKE))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"key\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void neues_ticket_liegt_im_posteingang_und_nicht_im_board() throws Exception {
        String key = createIntake();
        mvc.perform(get("/api/triage").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].key", hasItem(key)));
        mvc.perform(get("/api/board").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[*].cards[*].key", not(hasItem(key))));
    }

    @Test
    void annehmen_nimmt_das_ticket_aus_dem_posteingang_und_setzt_es_ins_board() throws Exception {
        String key = createIntake();
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/triage").with(AsPersona.as("lena")))
                .andExpect(jsonPath("$[*].key", not(hasItem(key))));
        mvc.perform(get("/api/board").with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.columns[*].cards[*].key", hasItem(key)));
    }

    @Test
    void ablehnen_verlangt_einen_grund_und_archiviert_das_ticket() throws Exception {
        String key = createIntake();
        mvc.perform(post("/api/triage/" + key + "/decline").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/triage/" + key + "/decline").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Nicht im Scope\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/triage").with(AsPersona.as("lena")))
                .andExpect(jsonPath("$[*].key", not(hasItem(key))));
    }

    @Test
    void entscheidung_ist_nur_einmal_moeglich() throws Exception {
        String key = createIntake();
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena"))).andExpect(status().isOk());
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena"))).andExpect(status().isConflict());
    }

    @Test
    void duplikat_braucht_ein_existierendes_original() throws Exception {
        String key = createIntake();
        mvc.perform(post("/api/triage/" + key + "/duplicate").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ofKey\":\"PROJ-99999\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/triage/" + key + "/duplicate").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ofKey\":\"" + key + "\"}"))
                .andExpect(status().isConflict());
    }
}
