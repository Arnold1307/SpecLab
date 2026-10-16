package de.acme.speclab.demo;

import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "speclab.ai.provider=scripted")
class DemoApiTest {
    @Autowired MockMvc mvc;

    @Test
    void statusShowsScriptedMode() throws Exception {
        mvc.perform(get("/api/demo/status").header("X-Persona", "lena"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.ai.scripted").value(true));
    }

    @Test
    void resetRestoresSeed() throws Exception {
        mvc.perform(post("/api/work-items/from-ticket").header("X-Persona", "lena")
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-381\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/demo/reset").header("X-Persona", "lena")).andExpect(status().isNoContent());
        mvc.perform(get("/api/tickets/open").header("X-Persona", "lena")).andExpect(jsonPath("$.length()").value(6));
        mvc.perform(get("/api/board").header("X-Persona", "lena")).andExpect(jsonPath("$.counts.all").value(22));
    }
}
