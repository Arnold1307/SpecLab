package de.acme.speclab.identity.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Shared login failure counter. PostgreSQL serializes the upsert for a key, so concurrent requests
 * and multiple backend instances use one counter. Only a digest of the client-address/username key
 * is stored; the original identifier is never written to the throttle table.
 */
@Component
public class LoginThrottle {

    public static final int MAX_FAILURES = 5;
    public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private static final String RECORD_FAILURE = """
            INSERT INTO login_throttle_state (key_hash, failure_count, window_started_at, locked_until, updated_at)
            VALUES (?, 1, CURRENT_TIMESTAMP, NULL, CURRENT_TIMESTAMP)
            ON CONFLICT (key_hash) DO UPDATE SET
              failure_count = CASE
                WHEN login_throttle_state.window_started_at <= CURRENT_TIMESTAMP - INTERVAL '15 minutes'
                  OR (login_throttle_state.locked_until IS NOT NULL
                      AND login_throttle_state.locked_until <= CURRENT_TIMESTAMP)
                THEN 1 ELSE login_throttle_state.failure_count + 1 END,
              window_started_at = CASE
                WHEN login_throttle_state.window_started_at <= CURRENT_TIMESTAMP - INTERVAL '15 minutes'
                  OR (login_throttle_state.locked_until IS NOT NULL
                      AND login_throttle_state.locked_until <= CURRENT_TIMESTAMP)
                THEN CURRENT_TIMESTAMP ELSE login_throttle_state.window_started_at END,
              locked_until = CASE
                WHEN login_throttle_state.window_started_at <= CURRENT_TIMESTAMP - INTERVAL '15 minutes'
                  OR (login_throttle_state.locked_until IS NOT NULL
                      AND login_throttle_state.locked_until <= CURRENT_TIMESTAMP)
                THEN NULL
                WHEN login_throttle_state.failure_count + 1 >= 5
                THEN CURRENT_TIMESTAMP + INTERVAL '15 minutes'
                ELSE NULL END,
              updated_at = CURRENT_TIMESTAMP
            """;

    private final JdbcTemplate jdbc;

    public LoginThrottle(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Remaining lock time for the key, or empty when login may be attempted. */
    public Optional<Duration> lockedFor(String key) {
        List<Long> seconds = jdbc.query("""
                SELECT GREATEST(1, CEIL(EXTRACT(EPOCH FROM (locked_until - CURRENT_TIMESTAMP))))::BIGINT
                FROM login_throttle_state
                WHERE key_hash = ? AND locked_until > CURRENT_TIMESTAMP
                """, (rs, row) -> rs.getLong(1), digestKey(key));
        return seconds.stream().findFirst().map(Duration::ofSeconds);
    }

    /** Counts a failed attempt; the fifth failure inside the window locks the key. */
    public void recordFailure(String key) {
        jdbc.update(RECORD_FAILURE, digestKey(key));
    }

    /** A successful login clears the counter for the key. */
    public void reset(String key) {
        jdbc.update("DELETE FROM login_throttle_state WHERE key_hash = ?", digestKey(key));
    }

    static String digestKey(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
