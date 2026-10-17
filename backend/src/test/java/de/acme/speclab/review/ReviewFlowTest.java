package de.acme.speclab.review;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "speclab.ai.provider=scripted")
class ReviewFlowTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    String vid;

    private void sse(String url) throws Exception {
        mvc.perform(asyncDispatch(mvc.perform(post(url).with(AsPersona.as("lena"))).andReturn()));
    }

    @BeforeEach
    void submittedSpec() throws Exception {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE demo_jira_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-347\"}"));
        String sid = JsonPath.read(mvc.perform(post("/api/work-items/PROJ-347/workshop").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        sse("/api/workshops/" + sid + "/next");
        String q = JsonPath.read(mvc.perform(get("/api/workshops/" + sid).with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.pendingQuestionId");
        mvc.perform(asyncDispatch(mvc.perform(post("/api/workshops/" + sid + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionId\":\"" + q + "\",\"text\":\"Stripe\"}")).andReturn()));
        sse("/api/work-items/PROJ-347/spec");
        vid = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/api/specs/" + vid + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true}")).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions vote(String who, String verdict, String comment) throws Exception {
        return mvc.perform(post("/api/specs/" + vid + "/approvals").with(AsPersona.as(who))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"" + verdict + "\",\"comment\":" + (comment == null ? "null" : "\"" + comment + "\"") + "}"));
    }

    @Test
    void reAndDevApproveMovesToImplementation() throws Exception {
        vote("lena", "APPROVED", null).andExpect(status().isOk()).andExpect(jsonPath("$.missingRoles[0]").value("DEV"));
        vote("lena", "APPROVED", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Du hast für diese Version bereits abgestimmt."));
        vote("tom", "APPROVED", null).andExpect(status().isOk()).andExpect(jsonPath("$.specStatus").value("APPROVED"));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("IMPLEMENTATION"))
           .andExpect(jsonPath("$.ticketStatus").value("In Progress"));
    }

    @Test
    void qaAndPoCannotApprove() throws Exception {
        vote("sara", "APPROVED", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Freigeben können nur RE und Dev."));
        vote("paul", "APPROVED", null).andExpect(status().isConflict());
    }

    @Test
    void changeRequestNeedsCommentAndCreatesVersionTwo() throws Exception {
        vote("tom", "CHANGES_REQUESTED", "  ").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bitte kurz beschreiben, was geändert werden soll."));
        vote("tom", "CHANGES_REQUESTED", "Retry-Grenze fehlt").andExpect(status().isOk());
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena"))).andExpect(jsonPath("$.stage").value("DRAFT"));
        mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.versionNo").value(2)).andExpect(jsonPath("$.status").value("DRAFT"));
        String v2 = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/specs/" + v2 + "/review").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.previousChangeRequest.comment").value("Retry-Grenze fehlt"))
           .andExpect(jsonPath("$.previousChangeRequest.personaName").value("Tom"));
        vote("lena", "APPROVED", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Diese Version ist nicht mehr in der Freigabe."));
    }

    @Test
    void commentsOnScenarioCanBeResolved() throws Exception {
        String scen = JsonPath.read(mvc.perform(get("/api/specs/" + vid).with(AsPersona.as("tom")))
                .andReturn().getResponse().getContentAsString(), "$.requirements[0].scenarios[0].id");
        String cid = JsonPath.read(mvc.perform(post("/api/specs/" + vid + "/comments").with(AsPersona.as("tom"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"anchorType\":\"SCENARIO\",\"anchorId\":\"" + scen + "\",\"text\":\"Wie lange warten?\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.comments[0].id");
        mvc.perform(patch("/api/comments/" + cid + "/resolve").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.comments[0].resolved").value(true));
    }
}
