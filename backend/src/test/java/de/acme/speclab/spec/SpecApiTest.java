package de.acme.speclab.spec;

import org.springframework.test.annotation.DirtiesContext;
import de.acme.speclab.identity.AsPersona;
import com.jayway.jsonpath.JsonPath;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpecApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    String vid;

    private String sse(MvcResult started) throws Exception {
        return mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
    }

    @BeforeEach
    void prepare() throws Exception {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE local_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-347\"}"));
        String sid = JsonPath.read(mvc.perform(post("/api/work-items/PROJ-347/workshop").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        sse(mvc.perform(post("/api/workshops/" + sid + "/next").with(AsPersona.as("lena"))).andReturn());
        String q = JsonPath.read(mvc.perform(get("/api/workshops/" + sid).with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.pendingQuestionId");
        sse(mvc.perform(post("/api/workshops/" + sid + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionId\":\"" + q + "\",\"text\":\"Stripe und PayPal\"}")).andReturn());
        String body = sse(mvc.perform(post("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andExpect(request().asyncStarted()).andReturn());
        assertThat(body).contains("event:message");
        vid = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void filesAndQualityAreAvailable() throws Exception {
        mvc.perform(get("/api/specs/" + vid + "/files").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[3].path").value("openspec/changes/payment-retry-bei-fehlgeschlagenen/specs/payment/spec.md"));
        mvc.perform(get("/api/specs/" + vid + "/quality").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.checks.length()").value(9))
           .andExpect(jsonPath("$.checks[0].code").value("COMPLETENESS"));
    }

    @Test
    void compareReportsNoChangesAgainstItself() throws Exception {
        mvc.perform(get("/api/specs/" + vid + "/compare/" + vid).with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.purposeChanged").value(false))
           .andExpect(jsonPath("$.addedRequirements.length()").value(0))
           .andExpect(jsonPath("$.changedRequirements.length()").value(0));
    }

    @Test
    void compareWithUnknownVersionIsNotFound() throws Exception {
        mvc.perform(get("/api/specs/" + vid + "/compare/" + java.util.UUID.randomUUID()).with(AsPersona.as("lena")))
           .andExpect(status().isNotFound());
    }

    @Test
    void submitWithWarningsNeedsAJustificationOfMinimumLength() throws Exception {
        mvc.perform(post("/api/specs/" + vid + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true,\"overrideReason\":\"zu kurz\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Begründung mit mindestens 10 Zeichen")));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value(org.hamcrest.Matchers.not("APPROVAL")));
    }

    @Test
    void submitNeedsConfirmationForWarningsAndOnlyOnce() throws Exception {
        mvc.perform(post("/api/specs/" + vid + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":false}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Vor dem Einreichen klären:")));
        mvc.perform(post("/api/specs/" + vid + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true,\"overrideReason\":\"Review-Fenster mit dem Owner abgestimmt\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("IN_REVIEW"))
           .andExpect(jsonPath("$.mergeRequestRef").value(nullValue()));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("APPROVAL"));
        Integer audited = jdbc.sql("SELECT count(*) FROM audit_log WHERE action = 'SPEC_SUBMITTED_WITH_FINDINGS' AND details::text LIKE '%Review-Fenster mit dem Owner abgestimmt%'").query(Integer.class).single();
        assertThat(audited).isEqualTo(1);
        mvc.perform(post("/api/specs/" + vid + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Diese Version wurde bereits eingereicht."));
        Integer transitions = jdbc.sql("SELECT count(*) FROM stage_transition t JOIN work_item w ON t.work_item_id = w.id WHERE w.key = 'PROJ-347' AND t.to_stage = 'APPROVAL'").query(Integer.class).single();
        assertThat(transitions).isEqualTo(1);
    }

    @Test
    void addScenarioValidatesInput() throws Exception {
        String req = JsonPath.read(mvc.perform(get("/api/specs/" + vid).with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.requirements[0].id");
        mvc.perform(post("/api/specs/" + vid + "/scenarios").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"requirementId\":\"" + req + "\",\"title\":\"\",\"given\":\"a\",\"when\":\"b\",\"then\":\"c\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.fields.title").value("Bitte einen Titel angeben."));
        mvc.perform(post("/api/specs/" + vid + "/scenarios").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"requirementId\":\"" + req + "\",\"title\":\"Neu\",\"given\":\"a\",\"when\":\"b\",\"then\":\"c\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.requirements[0].scenarios[?(@.title=='Neu')].origin").value("MANUAL"));
    }

    @Test
    void dependenciesAreValidatedOverHttp() throws Exception {
        String spec = mvc.perform(get("/api/specs/" + vid).with(AsPersona.as("lena"))).andReturn().getResponse().getContentAsString();
        String rid0 = JsonPath.read(spec, "$.requirements[0].id");
        String rid1 = JsonPath.read(spec, "$.requirements[1].id");
        String key0 = JsonPath.read(spec, "$.requirements[0].requirementKey");
        String key1 = JsonPath.read(spec, "$.requirements[1].requirementKey");
        String url = "/api/specs/" + vid + "/requirements/";

        // Ohne Anmeldung bzw. ohne CSRF-Token kommt nichts durch.
        mvc.perform(put(url + rid1 + "/dependencies").contentType(MediaType.APPLICATION_JSON).content("{\"dependsOn\":[]}"))
           .andExpect(status().is4xxClientError());
        mvc.perform(put(url + rid1 + "/dependencies").with(user("lena")).contentType(MediaType.APPLICATION_JSON).content("{\"dependsOn\":[]}"))
           .andExpect(status().isForbidden());

        mvc.perform(put(url + rid1 + "/dependencies").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest());
        mvc.perform(put(url + rid1 + "/dependencies").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dependsOn\":[null]}"))
           .andExpect(status().isBadRequest());

        mvc.perform(put(url + rid1 + "/dependencies").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dependsOn\":[\"" + key0 + "\"]}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.requirements[1].dependsOn[0]").value(key0));
        mvc.perform(put(url + rid0 + "/dependencies").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dependsOn\":[\"" + key1 + "\"]}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Zirkuläre Abhängigkeit zwischen Anforderungen."));
        mvc.perform(put(url + UUID.randomUUID() + "/dependencies").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"dependsOn\":[]}"))
           .andExpect(status().isNotFound());
    }
}
