package de.acme.speclab.settings.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "speclab.secret-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SettingsApiTest {

    @Autowired MockMvc mvc;

    @Test
    void nonAdminCannotReadSettings() throws Exception {
        mvc.perform(get("/api/admin/settings").with(AsPersona.as("tom", false)))
            .andExpect(status().isForbidden());
    }

    @Test
    void adminSavesAPlainSettingAndSeesIt() throws Exception {
        mvc.perform(put("/api/admin/settings/ai.model").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"qwen3.8-max\"}"))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/admin/settings").with(AsPersona.as("lena")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.key=='ai.model')].maskedValue").value("qwen3.8-max"));
    }

    @Test
    void secretIsSavedButOnlyReportedAsSet() throws Exception {
        mvc.perform(put("/api/admin/settings/ai.api-key").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"sk-top-secret-789\"}"))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/admin/settings").with(AsPersona.as("lena")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.key=='ai.api-key')].maskedValue").value("gesetzt"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sk-top-secret-789"))));
    }

    @Test
    void unknownSettingIsRejected() throws Exception {
        mvc.perform(put("/api/admin/settings/evil.key").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"x\"}"))
            .andExpect(status().isBadRequest());
    }
}
