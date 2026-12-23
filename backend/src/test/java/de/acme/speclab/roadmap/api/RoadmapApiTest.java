package de.acme.speclab.roadmap.api;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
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

/** Roadmap: Meilenstein anlegen, Ticket zuordnen, Fortschritt sehen, Termin ändern. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class RoadmapApiTest {

    private static final String DEFAULT = "00000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;

    private String createMilestone(String name, String target) throws Exception {
        String body = mvc.perform(post("/api/roadmap").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + DEFAULT + "\",\"name\":\"" + name + "\",\"targetOn\":\"" + target + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
    }

    private String acceptedTicket() throws Exception {
        String body = mvc.perform(post("/api/triage").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Roadmap-Test\",\"type\":\"Story\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String key = body.replaceAll(".*\"key\":\"([^\"]+)\".*", "$1");
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena"))).andExpect(status().isOk());
        return key;
    }

    @Test
    void ticket_erscheint_im_meilenstein_mit_fortschritt() throws Exception {
        String milestone = createMilestone("Release 1", "2099-09-30");
        String key = acceptedTicket();
        mvc.perform(put("/api/roadmap/items/" + key).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"milestoneId\":\"" + milestone + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/roadmap?projectId=" + DEFAULT).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$[?(@.id=='" + milestone + "')].items[*].key", hasItem(key)))
                .andExpect(jsonPath("$[?(@.id=='" + milestone + "')].progress.total", hasItem(1)))
                .andExpect(jsonPath("$[?(@.id=='" + milestone + "')].progress.percent", hasItem(0)));
    }

    @Test
    void termin_laesst_sich_verschieben() throws Exception {
        String milestone = createMilestone("Release 2", "2099-10-31");
        mvc.perform(put("/api/roadmap/" + milestone).with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Release 2\",\"targetOn\":\"2099-11-30\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/roadmap?projectId=" + DEFAULT).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$[?(@.id=='" + milestone + "')].targetOn", hasItem("2099-11-30")));
    }

    @Test
    void ohne_namen_gibt_es_keinen_meilenstein() throws Exception {
        mvc.perform(post("/api/roadmap").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + DEFAULT + "\",\"name\":\" \",\"targetOn\":\"2099-12-01\"}"))
                .andExpect(status().isBadRequest());
    }
}
