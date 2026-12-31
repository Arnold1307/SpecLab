package de.acme.speclab.identity.application;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Removes inactive throttle keys after their counters and locks have expired. */
@Component
public class LoginThrottleCleanupJob {

    private final JdbcTemplate jdbc;

    public LoginThrottleCleanupJob(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelay = 3_600_000)
    public void removeExpiredEntries() {
        jdbc.update("""
                DELETE FROM login_throttle_state
                WHERE updated_at < CURRENT_TIMESTAMP - INTERVAL '24 hours'
                  AND window_started_at < CURRENT_TIMESTAMP - INTERVAL '15 minutes'
                  AND (locked_until IS NULL OR locked_until <= CURRENT_TIMESTAMP)
                """);
    }
}
