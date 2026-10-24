package de.acme.speclab.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-24T10:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };
    private final LoginThrottle throttle = new LoginThrottle(clock);
    private static final String KEY = "10.0.0.7|lena";

    private void failTimes(int n) {
        for (int i = 0; i < n; i++) throttle.recordFailure(KEY);
    }

    @Test void fourFailuresDoNotLock() {
        failTimes(LoginThrottle.MAX_FAILURES - 1);
        assertThat(throttle.lockedFor(KEY)).isEmpty();
    }

    @Test void fifthFailureLocksForTheLockDuration() {
        failTimes(LoginThrottle.MAX_FAILURES);
        assertThat(throttle.lockedFor(KEY)).contains(LoginThrottle.LOCK_DURATION);
    }

    @Test void lockCountsDownAndExpires() {
        failTimes(LoginThrottle.MAX_FAILURES);
        now.set(now.get().plus(Duration.ofMinutes(5)));
        assertThat(throttle.lockedFor(KEY)).contains(Duration.ofMinutes(10));
        now.set(now.get().plus(Duration.ofMinutes(10)));
        assertThat(throttle.lockedFor(KEY)).isEmpty();
    }

    @Test void failuresOutsideTheWindowDoNotAccumulate() {
        failTimes(LoginThrottle.MAX_FAILURES - 1);
        now.set(now.get().plus(LoginThrottle.FAILURE_WINDOW).plusSeconds(1));
        failTimes(LoginThrottle.MAX_FAILURES - 1);
        assertThat(throttle.lockedFor(KEY)).isEmpty();
    }

    @Test void successfulLoginResetsTheCounter() {
        failTimes(LoginThrottle.MAX_FAILURES - 1);
        throttle.reset(KEY);
        failTimes(LoginThrottle.MAX_FAILURES - 1);
        assertThat(throttle.lockedFor(KEY)).isEmpty();
    }

    @Test void keysAreIndependent() {
        failTimes(LoginThrottle.MAX_FAILURES);
        assertThat(throttle.lockedFor("10.0.0.8|lena")).isEmpty();
        assertThat(throttle.lockedFor("10.0.0.7|max")).isEmpty();
    }

    @Test void forgetAllClearsEveryLock() {
        failTimes(LoginThrottle.MAX_FAILURES);
        throttle.forgetAll();
        assertThat(throttle.lockedFor(KEY)).isEmpty();
    }
}
