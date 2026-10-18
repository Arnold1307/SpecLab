package de.acme.speclab.integration.infrastructure;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Single-row state of the Jira poll: cursor, failure streak and backoff. Never holds the API token. */
@Component
public class JiraSyncStateRepository {

    public record State(Instant lastUpdated, int consecutiveFailures, Instant nextAttemptAt,
                        String lastError, Instant lastErrorAt, Instant lastSuccessAt) {}

    private static final int MAX_ERROR_LENGTH = 255;

    private final JdbcClient db;

    public JiraSyncStateRepository(JdbcClient db) {
        this.db = db;
    }

    public State read() {
        return db.sql("SELECT last_updated, consecutive_failures, next_attempt_at, last_error, last_error_at, "
                + "last_success_at FROM jira_sync_state WHERE id = 1")
            .query((rs, rowNum) -> new State(
                instant(rs.getObject(1, OffsetDateTime.class)),
                rs.getInt(2),
                instant(rs.getObject(3, OffsetDateTime.class)),
                rs.getString(4),
                instant(rs.getObject(5, OffsetDateTime.class)),
                instant(rs.getObject(6, OffsetDateTime.class))))
            .single();
    }

    public void advanceCursor(Instant updated) {
        db.sql("UPDATE jira_sync_state SET last_updated = :t WHERE id = 1")
            .param("t", offset(updated)).update();
    }

    /** Doubles the wait per failure in a row, starting at the poll interval, capped at {@code maxBackoff}. */
    public void recordFailure(String error, Duration pollInterval, Duration maxBackoff) {
        int failures = read().consecutiveFailures() + 1;
        long seconds = Math.min(pollInterval.toSeconds() << Math.min(failures - 1, 10), maxBackoff.toSeconds());
        Instant now = Instant.now();
        db.sql("UPDATE jira_sync_state SET consecutive_failures = :f, last_error = :e, last_error_at = :now, "
                + "next_attempt_at = :next WHERE id = 1")
            .param("f", failures)
            .param("e", truncate(error))
            .param("now", offset(now))
            .param("next", offset(now.plusSeconds(seconds)))
            .update();
    }

    /** A failed status write is shown next to the poll state; it does not start a poll backoff. */
    public void recordOutboundError(String error) {
        db.sql("UPDATE jira_sync_state SET last_error = :e, last_error_at = :now WHERE id = 1")
            .param("e", truncate(error))
            .param("now", offset(Instant.now()))
            .update();
    }

    public void recordSuccess() {
        db.sql("UPDATE jira_sync_state SET consecutive_failures = 0, next_attempt_at = NULL, last_error = NULL, "
                + "last_error_at = NULL, last_success_at = :now WHERE id = 1")
            .param("now", offset(Instant.now())).update();
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime offset(Instant value) {
        return OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    private static String truncate(String error) {
        if (error == null) return "Unbekannter Fehler";
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }
}
