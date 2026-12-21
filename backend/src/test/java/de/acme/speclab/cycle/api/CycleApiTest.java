package de.acme.speclab.cycle.api;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** Zyklen: planen, starten, Ticket zuordnen, abschließen mit Übertrag in den nächsten Zyklus. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class CycleApiTest {

    @Autowired MockMvc mvc;

    private String createCycle(String name, String from, String to) throws Exception {
        String body = mvc.perform(post("/api/cycles").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"00000000-0000-0000-0000-000000000001\",\"name\":\"" + name
                                + "\",\"startsOn\":\"" + from + "\",\"endsOn\":\"" + to + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
    }

    private String createAcceptedTicket() throws Exception {
        String body = mvc.perform(post("/api/triage").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Zyklus-Test\",\"type\":\"Story\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String key = body.replaceAll(".*\"key\":\"([^\"]+)\".*", "$1");
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena"))).andExpect(status().isOk());
        return key;
    }

    @Test
    void abschluss_verschiebt_offene_tickets_in_den_naechsten_zyklus() throws Exception {
        String a = createCycle("Zyklus A", "2099-01-05", "2099-01-19");
        String b = createCycle("Zyklus B", "2099-01-20", "2099-02-03");
        String key = createAcceptedTicket();

        mvc.perform(post("/api/cycles/" + a + "/start").with(AsPersona.as("lena"))).andExpect(status().isOk());
        mvc.perform(put("/api/cycles/assignments/" + key).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cycleId\":\"" + a + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cycles").with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.cycles[?(@.id=='" + a + "')].items[*].key", hasItem(key)));

        mvc.perform(post("/api/cycles/" + a + "/close").with(AsPersona.as("lena")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moved").value(1))
                .andExpect(jsonPath("$.nextCycle").value("Zyklus B"));
        mvc.perform(get("/api/cycles").with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.cycles[?(@.id=='" + b + "')].items[*].key", hasItem(key)));
    }

    @Test
    void zyklus_muss_zwischen_einer_und_acht_wochen_dauern() throws Exception {
        mvc.perform(post("/api/cycles").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"00000000-0000-0000-0000-000000000001\",\"name\":\"Zu kurz\","
                                + "\"startsOn\":\"2099-03-01\",\"endsOn\":\"2099-03-03\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void nur_ein_zyklus_ist_gleichzeitig_aktiv() throws Exception {
        String a = createCycle("Zyklus C", "2099-04-01", "2099-04-15");
        String b = createCycle("Zyklus D", "2099-04-16", "2099-04-30");
        mvc.perform(post("/api/cycles/" + a + "/start").with(AsPersona.as("lena"))).andExpect(status().isOk());
        mvc.perform(post("/api/cycles/" + b + "/start").with(AsPersona.as("lena"))).andExpect(status().isConflict());
    }
}
