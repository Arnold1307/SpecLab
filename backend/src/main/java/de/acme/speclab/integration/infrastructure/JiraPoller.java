package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.JiraStatusChanged;
import de.acme.speclab.integration.JiraUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Inbound sync: asks Jira for changes on linked tickets and publishes one event per change. The cursor moves
 * only after a poll succeeded, so a failed poll is repeated instead of skipped. Failures back off and are
 * visible through GET /api/integrations/jira/status.
 */
@Component
@ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "true")
class JiraPoller {

    private static final Logger log = LoggerFactory.getLogger(JiraPoller.class);
    // JQL reads dates in the API user's Jira time zone, which SpecLab does not know. Starting a day early covers
    // any offset; re-read changes are harmless because status sync is idempotent.
    private static final Duration OVERLAP = Duration.ofDays(1);
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);
    private static final DateTimeFormatter JQL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneOffset.UTC);

    private final JiraClient jira;
    private final ApplicationEventPublisher events;
    private final JdbcClient db;
    private final JiraSyncStateRepository syncState;
    private final JiraProperties props;

    JiraPoller(JiraClient jira, ApplicationEventPublisher events, JdbcClient db,
               JiraSyncStateRepository syncState, JiraProperties props) {
        this.jira = jira;
        this.events = events;
        this.db = db;
        this.syncState = syncState;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${speclab.jira.poll-interval}")
    void scheduledPoll() {
        poll();
    }

    void poll() {
        JiraSyncStateRepository.State state = syncState.read();
        if (state.nextAttemptAt() != null && Instant.now().isBefore(state.nextAttemptAt())) return;

        List<String> linked = db.sql("SELECT ticket_key FROM jira_link ORDER BY ticket_key").query(String.class).list();
        if (linked.isEmpty()) return;

        List<JiraIssue> changed;
        try {
            changed = jira.searchByJql(jql(linked, state.lastUpdated()), 100);
        } catch (JiraUnavailableException e) {
            log.warn("Jira poll failed ({} in a row), backing off: {}", state.consecutiveFailures() + 1, e.getMessage());
            syncState.recordFailure(e.getMessage(), props.pollInterval(), MAX_BACKOFF);
            return;
        }

        Instant newest = state.lastUpdated();
        for (JiraIssue issue : changed) {
            events.publishEvent(new JiraStatusChanged(issue.key(), issue.statusName(), issue.updated()));
            if (issue.updated() != null && (newest == null || issue.updated().isAfter(newest))) {
                newest = issue.updated();
            }
        }
        if (newest != null && !newest.equals(state.lastUpdated())) {
            syncState.advanceCursor(newest);
        }
        syncState.recordSuccess();
    }

    private String jql(List<String> keys, Instant cursor) {
        String keyList = keys.stream().map(k -> "\"" + k + "\"").collect(Collectors.joining(","));
        String since = cursor == null ? "" : " AND updated >= \"" + JQL_TIME.format(cursor.minus(OVERLAP)) + "\"";
        return "project = " + props.projectKey() + " AND key in (" + keyList + ")" + since + " ORDER BY updated ASC";
    }
}
