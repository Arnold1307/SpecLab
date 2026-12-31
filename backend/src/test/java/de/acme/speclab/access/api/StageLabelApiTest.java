package de.acme.speclab.access.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.hasItem;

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

/** Spaltennamen je Projekt: umbenennen wirkt aufs Board, leer setzt zurück, unbekannte Phasen werden abgelehnt. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class StageLabelApiTest {

    private static final String DEFAULT = "00000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;

    private void rename(String stage, String label) throws Exception {
        mvc.perform(put("/api/stage-labels?projectId=" + DEFAULT).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"" + stage + "\",\"label\":\"" + label + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void umbenennen_wirkt_auf_das_board() throws Exception {
        rename("DEV_TEST", "QA-Prüfung");
        mvc.perform(get("/api/board?projectId=" + DEFAULT).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.columns[?(@.stage=='DEV_TEST')].label", hasItem("QA-Prüfung")));
    }

    @Test
    void leerer_name_setzt_auf_den_standard_zurueck() throws Exception {
        rename("STAGING", "Vorabnahme");
        rename("STAGING", "   ");
        mvc.perform(get("/api/stage-labels?projectId=" + DEFAULT).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$[?(@.stage=='STAGING')].label", hasItem("Dev-Staging")));
    }

    @Test
    void phase_ohne_spalte_und_zu_lange_namen_werden_abgelehnt() throws Exception {
        mvc.perform(put("/api/stage-labels?projectId=" + DEFAULT).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"ARCHIVED\",\"label\":\"X\"}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/stage-labels?projectId=" + DEFAULT).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"DRAFT\",\"label\":\"" + "x".repeat(41) + "\"}"))
                .andExpect(status().isConflict());
    }
}
