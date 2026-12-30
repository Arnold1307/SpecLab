package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
    "speclab.jira.enabled=true",
    "speclab.jira.base-url=https://example.atlassian.net",
    "speclab.jira.email=bot@example.com",
    "speclab.jira.api-token=test-token",
    "speclab.jira.project-key=PROJ",
    "speclab.jira.poll-interval=1h"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JiraStatusApiTest {

    @Autowired MockMvc mvc;
    @MockitoBean JiraClient jira;

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mvc.perform(get("/api/integrations/jira/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void reportsEnabledStateAndFailureCount() throws Exception {
        // The database is shared with other test classes, so the count itself is not pinned here.
        mvc.perform(get("/api/integrations/jira/status").with(AsPersona.as("lena")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enabled").value(true))
            .andExpect(jsonPath("$.consecutiveFailures").isNumber());
    }
}
