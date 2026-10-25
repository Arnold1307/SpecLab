package de.acme.speclab.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.TestcontainersConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class LoginThrottleTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired LoginThrottle throttle;

    @BeforeEach
    void clearThrottleState() {
        jdbc.update("DELETE FROM login_throttle_state");
    }

    private static String freshKey() {
        return "10.0.0.7|user-" + UUID.randomUUID();
    }

    @Test
    void fifthFailureLocksAndAnotherInstanceObservesTheLock() {
        String key = freshKey();
        LoginThrottle anotherInstance = new LoginThrottle(jdbc);
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) throttle.recordFailure(key);

        assertThat(throttle.lockedFor(key)).isPresent().get().satisfies(duration ->
                assertThat(duration).isPositive().isLessThanOrEqualTo(LoginThrottle.LOCK_DURATION));
        assertThat(anotherInstance.lockedFor(key)).isPresent();
        assertThat(jdbc.queryForObject("SELECT key_hash FROM login_throttle_state", String.class))
                .isEqualTo(LoginThrottle.digestKey(key));
    }

    @Test
    void fourFailuresDoNotLockAndSuccessfulLoginResetsTheCounter() {
        String key = freshKey();
        for (int i = 0; i < LoginThrottle.MAX_FAILURES - 1; i++) throttle.recordFailure(key);
        assertThat(throttle.lockedFor(key)).isEmpty();

        throttle.reset(key);
        for (int i = 0; i < LoginThrottle.MAX_FAILURES - 1; i++) throttle.recordFailure(key);
        assertThat(throttle.lockedFor(key)).isEmpty();
    }

    @Test
    void differentClientOrUsernameGetsAnIndependentCounter() {
        String key = freshKey();
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) throttle.recordFailure(key);

        assertThat(throttle.lockedFor("10.0.0.8|" + key.substring(key.indexOf('|') + 1))).isEmpty();
        assertThat(throttle.lockedFor("10.0.0.7|another-user")).isEmpty();
    }

    @Test
    void failuresOutsideTheWindowStartANewCounter() {
        String key = freshKey();
        for (int i = 0; i < LoginThrottle.MAX_FAILURES - 1; i++) throttle.recordFailure(key);
        jdbc.update("""
                UPDATE login_throttle_state
                SET window_started_at = CURRENT_TIMESTAMP - INTERVAL '16 minutes'
                WHERE key_hash = ?
                """, LoginThrottle.digestKey(key));

        throttle.recordFailure(key);

        assertThat(throttle.lockedFor(key)).isEmpty();
    }

    @Test
    void expiredLockIsNoLongerReported() {
        String key = freshKey();
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) throttle.recordFailure(key);
        jdbc.update("""
                UPDATE login_throttle_state
                SET locked_until = CURRENT_TIMESTAMP - INTERVAL '1 second'
                WHERE key_hash = ?
                """, LoginThrottle.digestKey(key));

        assertThat(throttle.lockedFor(key)).isEmpty();
    }

    @Test
    void cleanupRemovesInactiveEntriesAfterOneDay() {
        String key = freshKey();
        throttle.recordFailure(key);
        jdbc.update("""
                UPDATE login_throttle_state
                SET window_started_at = CURRENT_TIMESTAMP - INTERVAL '26 hours',
                    updated_at = CURRENT_TIMESTAMP - INTERVAL '25 hours'
                WHERE key_hash = ?
                """, LoginThrottle.digestKey(key));

        new LoginThrottleCleanupJob(jdbc).removeExpiredEntries();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_throttle_state", Integer.class)).isZero();
    }

    @Test
    void concurrentFailuresFromSeparateInstancesShareAnAtomicCounter() throws Exception {
        String key = freshKey();
        LoginThrottle anotherInstance = new LoginThrottle(jdbc);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<java.util.concurrent.Future<?>> tasks = new ArrayList<>();
            for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) {
                LoginThrottle instance = i % 2 == 0 ? throttle : anotherInstance;
                tasks.add(pool.submit(() -> {
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("start timed out");
                    instance.recordFailure(key);
                    return null;
                }));
            }
            start.countDown();
            for (var task : tasks) task.get(10, TimeUnit.SECONDS);
        }

        assertThat(throttle.lockedFor(key)).isPresent();
    }
}
