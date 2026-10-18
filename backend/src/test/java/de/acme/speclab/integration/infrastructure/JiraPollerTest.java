package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.integration.JiraStatusChanged;
import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.TicketSystem;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

// The interval is set high so the scheduler never fires during the test; poll() is called directly.
@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
    "speclab.jira.enabled=true",
    "speclab.jira.base-url=https://example.atlassian.net",
    "speclab.jira.email=bot@example.com",
    "speclab.jira.api-token=test-token",
    "speclab.jira.project-key=PROJ",
    "speclab.jira.poll-interval=1h"
})
@RecordApplicationEvents
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JiraPollerTest {

    @Autowired TicketSystem tickets;
    @Autowired JiraPoller poller;
    @Autowired ApplicationEvents events;
    @Autowired JdbcClient db;
    @MockitoBean JiraClient jira;

    @Test
    void changedLinkedTicketPublishesItsNewStatusAndAdvancesTheCursor() {
        tickets.link("PROJ-401");
        Instant changed = Instant.parse("2026-10-18T10:00:00Z");
        when(jira.searchByJql(anyString(), anyInt())).thenReturn(List.of(
            new JiraIssue("PROJ-401", "Login", null, "Story", "High", "Done", changed)));

        poller.poll();

        assertThat(events.stream(JiraStatusChanged.class)).singleElement().satisfies(e -> {
            assertThat(e.ticketKey()).isEqualTo("PROJ-401");
            assertThat(e.statusName()).isEqualTo("Done");
        });
        assertThat(cursor()).isEqualTo(changed);
    }

    @Test
    void unavailableJiraLeavesTheCursorAndPublishesNothing() {
        tickets.link("PROJ-402");
        Instant before = cursor();
        when(jira.searchByJql(anyString(), anyInt()))
            .thenThrow(new JiraUnavailableException("Jira ist nicht erreichbar", null));

        poller.poll();

        assertThat(cursor()).isEqualTo(before);
        assertThat(events.stream(JiraStatusChanged.class)).noneMatch(e -> e.ticketKey().equals("PROJ-402"));
    }

    private Instant cursor() {
        return db.sql("SELECT last_updated FROM jira_sync_state WHERE id = 1").query(OffsetDateTime.class)
            .optional().map(OffsetDateTime::toInstant).orElse(null);
    }
}
