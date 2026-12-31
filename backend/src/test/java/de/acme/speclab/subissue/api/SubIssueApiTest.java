package de.acme.speclab.subissue.api;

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

/** Teilaufgaben: anlegen, zuordnen, Kreise verhindern, wieder lösen. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class SubIssueApiTest {

    @Autowired MockMvc mvc;

    private String acceptedParent() throws Exception {
        String body = mvc.perform(post("/api/triage").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Großes Feature\",\"type\":\"Story\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String key = body.replaceAll(".*\"key\":\"([^\"]+)\".*", "$1");
        mvc.perform(post("/api/triage/" + key + "/accept").with(AsPersona.as("lena"))).andExpect(status().isOk());
        return key;
    }

    private String childOf(String parent, String title) throws Exception {
        String body = mvc.perform(post("/api/sub-issues/" + parent).with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"type\":\"Task\",\"priority\":\"LOW\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"key\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void teilaufgabe_erscheint_beim_elternteil_und_zeigt_den_fortschritt() throws Exception {
        String parent = acceptedParent();
        String child = childOf(parent, "Teil A");
        mvc.perform(get("/api/sub-issues/" + parent).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.children[*].key", hasItem(child)))
                .andExpect(jsonPath("$.total", is(1)))
                .andExpect(jsonPath("$.done", is(0)));
        mvc.perform(get("/api/sub-issues/" + child).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.parent.key", is(parent)));
    }

    @Test
    void kreise_und_selbstbezug_werden_abgelehnt() throws Exception {
        String parent = acceptedParent();
        String child = childOf(parent, "Teil B");
        mvc.perform(put("/api/sub-issues/" + parent + "/parent").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"parentKey\":\"" + child + "\"}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/sub-issues/" + child + "/parent").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"parentKey\":\"" + child + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void teilaufgabe_laesst_sich_wieder_loesen() throws Exception {
        String parent = acceptedParent();
        String child = childOf(parent, "Teil C");
        mvc.perform(put("/api/sub-issues/" + child + "/parent").with(AsPersona.as("lena"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/sub-issues/" + parent).with(AsPersona.as("lena")))
                .andExpect(jsonPath("$.total", is(0)));
    }
}
