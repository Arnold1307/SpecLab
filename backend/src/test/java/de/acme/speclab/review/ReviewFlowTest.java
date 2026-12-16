package de.acme.speclab.review;

import org.springframework.test.annotation.DirtiesContext;
import de.acme.speclab.identity.AsPersona;
import com.jayway.jsonpath.JsonPath;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import de.acme.speclab.shared.events.SpecHandoffAccepted;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The flow starts from a draft spec: SpecSubmitted must move it to proposal, so auto-approve is on here.
@SpringBootTest(properties = "workflow.auto-approve=true")
// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ReviewFlowTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEventPublisher publisher;
    String vid;
    String featureId;

    private void sse(String url) throws Exception {
        mvc.perform(asyncDispatch(mvc.perform(post(url).with(AsPersona.as("lena"))).andReturn()));
    }

    @BeforeEach
    void submittedSpec() throws Exception {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE local_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        featureId = JsonPath.read(mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-347\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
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
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true,\"overrideReason\":\"Review-Fenster mit dem Owner abgestimmt\"}")).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions vote(String who, String decision, String comment) throws Exception {
        return mvc.perform(post("/api/features/" + featureId + "/workflow/approve").with(AsPersona.as(who))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"" + decision + "\",\"comment\":" + (comment == null ? "null" : "\"" + comment + "\"") + "}"));
    }

    // Q-1: Gate 1 (Proposal) wird von Reviewer und PO freigegeben; DEV allein reicht nicht.
    @Test
    void reviewerAndPoApproveViaWorkflowMovesToApprovedNotImplementation() throws Exception {
        vote("rita", "APPROVED", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGate.approvedCount").value(1));
        vote("rita", "APPROVED", null).andExpect(status().isConflict());
        vote("paul", "APPROVED", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGate.met").value(true));
        // Q-3: nach Gate 1 APPROVED, noch nicht IMPLEMENTATION.
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("APPROVED"));
        mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void authorCannotApproveOwnSpecEvenWithAnEligibleReviewerRole() throws Exception {
        jdbc.sql("UPDATE spec_version SET created_by = 'paul' WHERE id = ?")
                .param(UUID.fromString(vid)).update();

        vote("paul", "APPROVED", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Die Autorin oder der Autor darf die eigene Spec nicht freigeben."));
    }

    @Test
    void devCannotPassGate1EvenWithPoApproval() throws Exception {
        vote("tom", "APPROVED", null).andExpect(status().isConflict());
        vote("paul", "APPROVED", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGate.met").value(false));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("APPROVAL"));
    }

    // Q-3: IMPLEMENTATION erst mit der Empfangsbestätigung "accepted" (Ereignis SpecHandoffAccepted).
    @Test
    void handoffAcceptedAfterGate1StartsImplementation() throws Exception {
        vote("rita", "APPROVED", null).andExpect(status().isOk());
        vote("paul", "APPROVED", null).andExpect(status().isOk());
        String workItemId = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String specId = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        publisher.publishEvent(new SpecHandoffAccepted(UUID.fromString(workItemId), UUID.fromString(specId), "PROJ-347-v1"));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("IMPLEMENTATION"))
           .andExpect(jsonPath("$.ticketStatus").value("In Progress"));
    }

    @Test
    void reAndQaCannotApproveProposalStage() throws Exception {
        vote("lena", "APPROVED", null).andExpect(status().isConflict());
        vote("sara", "APPROVED", null).andExpect(status().isConflict());
    }

    @Test
    void changeRequestNeedsCommentAndCreatesVersionTwo() throws Exception {
        vote("rita", "REJECTED", "  ").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bitte kurz beschreiben, was geändert werden soll."));
        vote("rita", "REJECTED", "Retry-Grenze fehlt").andExpect(status().isOk())
                .andExpect(jsonPath("$.paused").value(true));
        mvc.perform(get("/api/work-items/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.stage").value("DRAFT"));
        mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.versionNo").value(2))
           .andExpect(jsonPath("$.status").value("DRAFT"));
        String v2 = JsonPath.read(mvc.perform(get("/api/work-items/PROJ-347/spec").with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/specs/" + v2 + "/review").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.previousChangeRequest.comment").value("Retry-Grenze fehlt"))
           .andExpect(jsonPath("$.previousChangeRequest.personaName").value("Rita"));
        mvc.perform(post("/api/specs/" + v2 + "/submit").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWarnings\":true,\"overrideReason\":\"Review-Fenster mit dem Owner abgestimmt\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/features/" + featureId + "/workflow").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.paused").value(false));
    }

    @Test
    void legacyApprovalEndpointsReturn410Gone() throws Exception {
        mvc.perform(post("/api/specs/" + vid + "/approvals").with(AsPersona.as("tom"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"APPROVED\"}"))
                .andExpect(status().isGone());
        mvc.perform(post("/api/specs/" + vid + "/gate1-approvals").with(AsPersona.as("tom"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"DEV\",\"comment\":\"ok\"}"))
                .andExpect(status().isGone());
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
