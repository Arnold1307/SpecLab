package de.acme.speclab.workshop;

import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.jayway.jsonpath.JsonPath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Mutates the shared seed (PROJ-347). Closing the context lets later classes with the same config start on a fresh database.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class WorkshopApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    String sessionId;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.sql("DELETE FROM work_item WHERE key IN ('PROJ-347','PROJ-380')").update();
        jdbc.sql("UPDATE local_ticket SET linked = false WHERE key IN ('PROJ-347','PROJ-380')").update();
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-347\"}"));
        MvcResult r = mvc.perform(post("/api/work-items/PROJ-347/workshop").with(AsPersona.as("lena")))
                .andExpect(status().isOk()).andReturn();
        sessionId = JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    private String sse(MvcResult started) throws Exception {
        MvcResult done = mvc.perform(asyncDispatch(started)).andExpect(status().isOk()).andReturn();
        return done.getResponse().getContentAsString();
    }

    private String firstQuestionId() throws Exception {
        MvcResult started = mvc.perform(post("/api/workshops/" + sessionId + "/next").with(AsPersona.as("lena")))
                .andExpect(request().asyncStarted()).andReturn();
        String body = sse(started);
        assertThat(body).contains("event:status").contains("event:message").contains("Zahlungsanbieter");
        return JsonPath.read(mvc.perform(get("/api/workshops/" + sessionId).with(AsPersona.as("lena")))
                .andReturn().getResponse().getContentAsString(), "$.pendingQuestionId");
    }

    @Test
    void answerStreamsNextQuestion() throws Exception {
        String q = firstQuestionId();
        MvcResult started = mvc.perform(post("/api/workshops/" + sessionId + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"questionId\":\"" + q + "\",\"text\":\"Stripe und PayPal, SEPA nur lesend\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        assertThat(sse(started)).contains("Soft Declines").contains("Stripe und PayPal, SEPA nur lesend");
    }

    @Test
    void blankOrTooLongAnswerIs400AndNothingIsStored() throws Exception {
        String q = firstQuestionId();
        mvc.perform(post("/api/workshops/" + sessionId + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionId\":\"" + q + "\",\"text\":\"   \"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.fields.text").value("Bitte eine Antwort auswählen oder eingeben."));
        String longText = "x".repeat(2001);
        mvc.perform(post("/api/workshops/" + sessionId + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"questionId\":\"" + q + "\",\"text\":\"" + longText + "\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.fields.text").value("Höchstens 2000 Zeichen."));
        mvc.perform(get("/api/workshops/" + sessionId).with(AsPersona.as("lena")))
           .andExpect(jsonPath("$.messages.length()").value(1));
    }

    @Test
    void secondAnswerIs409AsJsonBeforeAnyStream() throws Exception {
        String q = firstQuestionId();
        String body = "{\"questionId\":\"" + q + "\",\"text\":\"Stripe\"}";
        MvcResult started = mvc.perform(post("/api/workshops/" + sessionId + "/answers").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        sse(started);
        mvc.perform(post("/api/workshops/" + sessionId + "/answers").with(AsPersona.as("tom"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Diese Frage wurde gerade von Lena beantwortet."));
    }

    @Test
    void stepChangeAndInvalidJump() throws Exception {
        mvc.perform(post("/api/workshops/" + sessionId + "/step").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"step\":\"HANDOVER\"}"))
           .andExpect(status().isConflict());
        mvc.perform(post("/api/workshops/" + sessionId + "/step").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"step\":\"CHALLENGE\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.step").value("CHALLENGE"));
    }
}
