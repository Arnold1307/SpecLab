package de.acme.speclab.persona;

import de.acme.speclab.TestcontainersConfig;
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
    void listsFourPersonasWithoutHeader() throws Exception {
        mvc.perform(get("/api/personas"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(4))
           .andExpect(jsonPath("$[0].id").value("lena"))
           .andExpect(jsonPath("$[0].role").value("RE"));
    }

    @Test
    void otherEndpointsRejectMissingHeader() throws Exception {
        mvc.perform(get("/api/persona-check"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.detail").value("Bitte oben rechts eine Person auswählen."));
    }

    @Test
    void rejectsUnknownOrWronglyCasedPersona() throws Exception {
        mvc.perform(get("/api/persona-check").header("X-Persona", "LENA"))
           .andExpect(status().isBadRequest());
        mvc.perform(get("/api/persona-check").header("X-Persona", "nobody"))
           .andExpect(status().isBadRequest());
    }

    @Test
    void resolvesKnownPersona() throws Exception {
        mvc.perform(get("/api/persona-check").header("X-Persona", "tom"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.role").value("DEV"));
    }
}
