package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.AsPersona;
import de.acme.speclab.integration.JiraUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// A Jira outage must reach the user as 503 with a readable message, not as a generic server error.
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
class JiraErrorMappingTest {

    @Autowired MockMvc mvc;
    @MockitoBean JiraClient jira;

    @Test
    void jiraOutageOnTicketSearchIsServiceUnavailable() throws Exception {
        when(jira.searchByJql(anyString(), anyInt()))
            .thenThrow(new JiraUnavailableException("Jira ist nicht erreichbar", null));

        mvc.perform(get("/api/tickets/open").with(AsPersona.as("lena")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.detail").value("Jira ist nicht erreichbar"));
    }
}
