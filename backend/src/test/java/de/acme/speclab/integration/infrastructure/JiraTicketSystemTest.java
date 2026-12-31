package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.LocalTickets;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.integration.TicketView;
import de.acme.speclab.shared.DomainRuleViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Full context with Jira enabled; JiraClient is replaced by a mock so no test ever calls the real sandbox.
// Context is closed afterwards, because enabling Jira removes the local adapter for everything after it.
@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
    "speclab.jira.enabled=true",
    "speclab.jira.base-url=https://example.atlassian.net",
    "speclab.jira.email=bot@example.com",
    "speclab.jira.api-token=test-token",
    "speclab.jira.project-key=PROJ"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JiraTicketSystemTest {

    @Autowired TicketSystem tickets;
    @MockitoBean JiraClient jira;
    @Autowired JiraSyncStateRepository syncState;
    @Autowired LocalTickets localTickets;

    @Test
    void linkingTheSameTicketTwiceIsRejected() {
        tickets.link("PROJ-101");

        assertThatThrownBy(() -> tickets.link("PROJ-101"))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("PROJ-101");
    }

    @Test
    void malformedTicketKeyIsNotLinked() {
        assertThatThrownBy(() -> tickets.link("PROJ-1\" OR key != \""))
            .isInstanceOf(DomainRuleViolation.class);
    }

    @Test
    void malformedTicketKeyNeverReachesJira() {
        assertThat(tickets.get("PROJ-1) OR (1=1")).isEmpty();

        verify(jira, never()).getIssue(anyString());
    }

    @Test
    void openListExcludesTicketsAlreadyLinked() {
        tickets.link("PROJ-201");
        when(jira.searchByJql(anyString(), anyInt())).thenReturn(List.of(
            issue("PROJ-201", "Linked"), issue("PROJ-202", "Free")));

        assertThat(tickets.listOpen(null, null, null)).extracting(TicketView::key).containsExactly("PROJ-202");
    }

    @Test
    void createsTicketInJiraAndReturnsTheCreatedIssue() {
        when(jira.createIssue(any(TicketDraft.class))).thenReturn("PROJ-306");
        when(jira.getIssue("PROJ-306")).thenReturn(Optional.of(
                issue("PROJ-306", "Neu")));

        assertThat(tickets.create(new TicketDraft("Neu", "Story", "High", "x")).key()).isEqualTo("PROJ-306");

        verify(jira).createIssue(any(TicketDraft.class));
    }

    @Test
    void statusUpdateUsesTheTransitionThatTargetsTheStatus() {
        when(jira.transitions("PROJ-301")).thenReturn(List.of(
            new JiraTransition("21", "In Review"), new JiraTransition("31", "Done")));

        tickets.updateStatus("PROJ-301", "Done");

        verify(jira).transition("PROJ-301", "31");
    }

    @Test
    void repeatedStatusWriteIsSkippedWhenTheTicketAlreadyHasThatStatus() {
        // Feature and workflow paths may both send the same status; the second write must not fail.
        when(jira.getIssue("PROJ-304")).thenReturn(Optional.of(
            new JiraIssue("PROJ-304", "Done already", null, "Story", "High", "Done", Instant.now())));

        tickets.updateStatus("PROJ-304", "Done");

        verify(jira, never()).transition(anyString(), anyString());
    }

    @Test
    void statusWithoutMatchingTransitionIsRejected() {
        when(jira.transitions("PROJ-302")).thenReturn(List.of(new JiraTransition("21", "In Review")));

        assertThatThrownBy(() -> tickets.updateStatus("PROJ-302", "Done"))
            .isInstanceOf(DomainRuleViolation.class)
            .hasMessageContaining("Done");
    }

    @Test
    void jiraOutageDuringStatusUpdateSurfacesAsUnavailable() {
        when(jira.transitions("PROJ-303")).thenThrow(new JiraUnavailableException("Jira ist nicht erreichbar", null));

        assertThatThrownBy(() -> tickets.updateStatus("PROJ-303", "Done"))
            .isInstanceOf(JiraUnavailableException.class);
    }

    @Test
    void outboundFailureIsRecordedSoTheStatusEndpointShowsIt() {
        when(jira.transitions("PROJ-305")).thenThrow(new JiraUnavailableException("Jira antwortet mit HTTP 401", null));

        assertThatThrownBy(() -> tickets.updateStatus("PROJ-305", "Done")).isInstanceOf(JiraUnavailableException.class);

        JiraSyncStateRepository.State state = syncState.read();
        assertThat(state.lastError()).isEqualTo("Jira antwortet mit HTTP 401");
        assertThat(state.lastErrorAt()).isNotNull();
    }

    @Test
    void specTicketsStayLocalWhileJiraIsEnabled() {
        TicketView local = localTickets.create(new TicketDraft("Aus Spec", "Story", "MEDIUM", "speclab:jira-mode"));

        assertThat(localTickets.findByMarker("speclab:jira-mode")).map(TicketView::key).contains(local.key());
        verifyNoInteractions(jira);
    }

    private static JiraIssue issue(String key, String summary) {
        return new JiraIssue(key, summary, null, "Story", "High", "To Do", Instant.now());
    }
}
