package de.acme.speclab.demo;

import de.acme.speclab.TestcontainersConfig;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Same context configuration as DemoResetSecurityTest. Accounts come from DemoAccountSeeder.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
@TestPropertySource(properties = "speclab.ai.provider=scripted")
class DemoApiTest {
    @Autowired MockMvc mvc;

    @Test
    void statusShowsScriptedMode() throws Exception {
        mvc.perform(get("/api/demo/status").cookie(lena()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.ai.scripted").value(true));
    }

    @Test
    void resetRestoresSeed() throws Exception {
        Cookie lena = lena();
        mvc.perform(DemoLogin.withCsrf(mvc, post("/api/work-items/from-ticket"), lena)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ticketKey\":\"PROJ-381\"}")).andExpect(status().isCreated());
        mvc.perform(DemoLogin.withCsrf(mvc, post("/api/demo/reset"), lena)).andExpect(status().isNoContent());
        // The reset ended every session; log in again.
        Cookie again = lena();
        mvc.perform(get("/api/tickets/open").cookie(again)).andExpect(jsonPath("$.length()").value(6));
        mvc.perform(get("/api/board").cookie(again)).andExpect(jsonPath("$.counts.all").value(22));
    }

    private Cookie lena() throws Exception {
        return DemoLogin.login(mvc, "lena", DemoResetSecurityTest.DEMO_PASSWORD);
    }
}
