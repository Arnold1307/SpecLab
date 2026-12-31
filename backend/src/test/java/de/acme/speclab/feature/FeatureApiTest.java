package de.acme.speclab.feature;

import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class FeatureApiTest {
    @Autowired MockMvc mvc;

    @Test
    void ticketDetailCarriesWikiHintWithSource() throws Exception {
        mvc.perform(get("/api/tickets/PROJ-347").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.ticket.title").value("Payment-Retry bei fehlgeschlagenen Transaktionen"))
           .andExpect(jsonPath("$.hint.ref").value("wiki/payment.md@a3f9c2"));
    }

    @Test
    void createFromTicketThenDuplicateGives409() throws Exception {
        String body = "{\"ticketKey\":\"PROJ-347\"}";
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.key").value("PROJ-347"))
           .andExpect(jsonPath("$.stage").value("DRAFT"));
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Zu PROJ-347 gibt es schon ein Feature."));
        mvc.perform(get("/api/tickets/open").with(AsPersona.as("lena")))
           .andExpect(jsonPath("$[?(@.key=='PROJ-347')]").isEmpty());
    }

    @Test
    void createTicketValidatesTitle() throws Exception {
        mvc.perform(post("/api/tickets").with(AsPersona.as("lena")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"  \",\"type\":\"Story\",\"priority\":\"LOW\",\"description\":\"\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.fields.title").value("Bitte einen Titel angeben."));
    }

    @Test
    void poCannotMoveCards() throws Exception {
        mvc.perform(post("/api/work-items/from-ticket").with(AsPersona.as("lena"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-380\"}"));
        mvc.perform(patch("/api/work-items/PROJ-380/stage").with(AsPersona.as("paul"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"DEV_TEST\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Das Board ist für deine Rolle in diesem Projekt nur lesbar."));
    }
}
