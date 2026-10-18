package de.acme.speclab.settings.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.ai.AiConnectionUpdater;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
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
    @MockitoBean AiConnectionUpdater aiConnection;
    @MockitoBean de.acme.speclab.integration.JiraConnectionUpdater jiraConnection;

    @Test
    void changingJiraProjectKeyAppliesTheConnectionBeforeItIsSaved() throws Exception {
        mvc.perform(put("/api/admin/settings/jira.project-key").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"OPS\"}"))
            .andExpect(status().isNoContent());

        verify(jiraConnection).apply(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq("OPS"));
    }

    @Test
    void aRejectedJiraConnectionIsNotSaved() throws Exception {
        doThrow(new IllegalStateException("Jira ist beim Start nicht aktiviert."))
            .when(jiraConnection).apply(anyString(), anyString(), anyString(), anyString());

        mvc.perform(put("/api/admin/settings/jira.email").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"bot@example.com\"}"))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/admin/settings").with(AsPersona.as("lena")))
            .andExpect(jsonPath("$[?(@.key=='jira.email')].present").value(false));
    }

    @Test
    void changingAiModelRebuildsTheConnectionBeforeItIsSaved() throws Exception {
        mvc.perform(put("/api/admin/settings/ai.model").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"qwen3.8-max\"}"))
            .andExpect(status().isNoContent());

        verify(aiConnection).apply(anyString(), anyString(), org.mockito.ArgumentMatchers.eq("qwen3.8-max"));
    }

    @Test
    void aRejectedAiConnectionIsNotSaved() throws Exception {
        doThrow(new IllegalStateException("KI-Verbindung konnte nicht aufgebaut werden: ungültig"))
            .when(aiConnection).apply(anyString(), anyString(), anyString());

        mvc.perform(put("/api/admin/settings/ai.base-url").with(AsPersona.as("lena"))
                .contentType("application/json").content("{\"value\":\"not a url\"}"))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/admin/settings").with(AsPersona.as("lena")))
            .andExpect(jsonPath("$[?(@.key=='ai.base-url')].present").value(false));
    }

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
