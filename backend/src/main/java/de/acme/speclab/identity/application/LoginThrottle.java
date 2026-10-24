package de.acme.speclab.identity.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Locks a login key after repeated failures. The key is client address plus username, so an attacker
 * can only lock out the account for their own address and never every user of a shared proxy.
 *
 * <p>State is in memory: a second backend instance would have its own counters. That matches the
 * single-instance deployment in docs/08-operations.md; a shared store is needed before scaling out.
 */
@Component
public class LoginThrottle {

    public static final int MAX_FAILURES = 5;
    public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private static final int PRUNE_THRESHOLD = 10_000;

    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginThrottle() {
        this(Clock.systemUTC());
    }

    LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Remaining lock time for the key, or empty when login may be attempted. */
    public Optional<Duration> lockedFor(String key) {
        Attempts current = attempts.get(key);
        if (current == null || current.lockedUntil() == null) return Optional.empty();
        Instant now = clock.instant();
        if (!now.isBefore(current.lockedUntil())) {
            attempts.remove(key, current);
            return Optional.empty();
        }
        return Optional.of(Duration.between(now, current.lockedUntil()));
    }

    /** Counts a failed attempt; the {@value #MAX_FAILURES}th failure inside the window locks the key. */
    public void recordFailure(String key) {
        Instant now = clock.instant();
        attempts.compute(key, (k, current) -> {
            if (current == null || current.windowStart().plus(FAILURE_WINDOW).isBefore(now)) {
                return new Attempts(1, now, null);
            }
            int failures = current.failures() + 1;
            Instant lockedUntil = failures >= MAX_FAILURES ? now.plus(LOCK_DURATION) : null;
            return new Attempts(failures, current.windowStart(), lockedUntil);
        });
        if (attempts.size() > PRUNE_THRESHOLD) prune(now);
    }

    /** A successful login clears the counter for the key. */
    public void reset(String key) {
        attempts.remove(key);
    }

    /** Drops every counter. For test isolation only; production code never calls this. */
    public void forgetAll() {
        attempts.clear();
    }

    private void prune(Instant now) {
        attempts.entrySet().removeIf(e -> e.getValue().lockedUntil() == null
                ? e.getValue().windowStart().plus(FAILURE_WINDOW).isBefore(now)
                : !now.isBefore(e.getValue().lockedUntil()));
    }

    private record Attempts(int failures, Instant windowStart, Instant lockedUntil) {}
}
