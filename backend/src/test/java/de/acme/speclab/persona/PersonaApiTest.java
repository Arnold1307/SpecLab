package de.acme.speclab.persona;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class PersonaApiTest {
    @Autowired MockMvc mvc;

    @Test
    void listsFourPersonasWithSession() throws Exception {
        mvc.perform(get("/api/personas").with(AsPersona.as("lena")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(4))
           .andExpect(jsonPath("$[0].id").value("lena"))
           .andExpect(jsonPath("$[0].role").value("RE"));
    }

    @Test
    void personaListRequiresSession() throws Exception {
        mvc.perform(get("/api/personas"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void otherEndpointsRequireSession() throws Exception {
        mvc.perform(get("/api/persona-check"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void resolvesPersonaOfSession() throws Exception {
        mvc.perform(get("/api/persona-check").with(AsPersona.as("tom")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value("tom"))
           .andExpect(jsonPath("$.role").value("DEV"));
    }
}
