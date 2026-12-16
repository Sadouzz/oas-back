package sn.oas.facturation.features.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LoginRateLimiterTest {

    @Test
    void limitsAttemptsByIpAndResetsAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
        LoginRateLimiter limiter = new LoginRateLimiter(clock);

        for (int attempt = 0; attempt < 30; attempt++) {
            limiter.assertAllowed("user" + attempt, "192.0.2.1");
        }
        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> limiter.assertAllowed("another-user", "192.0.2.1"));
        assertEquals(429, blocked.getStatusCode().value());

        clock.advance(Duration.ofMinutes(15));
        limiter.assertAllowed("another-user", "192.0.2.1");
    }

    @Test
    void locksAccountTemporarilyAfterRepeatedFailuresAndSuccessClearsFailures() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
        LoginRateLimiter limiter = new LoginRateLimiter(clock);

        for (int attempt = 0; attempt < 10; attempt++) {
            limiter.assertAllowed("Person@example.test", "192.0.2." + (attempt + 1));
            limiter.recordFailure("Person@example.test");
        }
        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> limiter.assertAllowed("person@example.test", "192.0.2.50"));
        assertEquals(429, blocked.getStatusCode().value());

        clock.advance(Duration.ofMinutes(15));
        limiter.assertAllowed("person@example.test", "192.0.2.50");
        limiter.recordFailure("person@example.test");
        limiter.recordSuccess("PERSON@example.test");
        limiter.assertAllowed("person@example.test", "192.0.2.51");
    }

    @Test
    void sendsAtMostOneConnectionAlertPerAccountAndCooldown() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
        LoginRateLimiter limiter = new LoginRateLimiter(clock);

        assertTrue(limiter.claimLoginNotification("User@example.test"));
        assertFalse(limiter.claimLoginNotification("user@example.test"));
        clock.advance(Duration.ofMinutes(15));
        assertTrue(limiter.claimLoginNotification("user@example.test"));
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;

        private MutableClock(Instant initial) {
            this.instant = new AtomicReference<>(initial);
        }

        private void advance(Duration duration) {
            instant.updateAndGet(value -> value.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }
}
