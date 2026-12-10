package sn.oas.facturation.features.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Process-local protection for the public sign-in endpoint. */
@Component
public class LoginRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;
    private static final Duration NOTIFICATION_COOLDOWN = Duration.ofMinutes(15);

    private final ConcurrentHashMap<String, Counter> attemptsByIp = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Counter> failuresByAccount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> notificationTimes = new ConcurrentHashMap<>();
    private final AtomicLong operations = new AtomicLong();
    private final Clock clock;

    @Value("${app.security.login.attempt-window:PT15M}")
    private Duration attemptWindow = Duration.ofMinutes(15);

    @Value("${app.security.login.max-attempts-per-ip:30}")
    private int maxAttemptsPerIp = 30;

    @Value("${app.security.login.max-failures-per-account:10}")
    private int maxFailuresPerAccount = 10;

    public LoginRateLimiter() {
        this(Clock.systemUTC());
    }

    LoginRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public void assertAllowed(String username, String ipAddress) {
        Instant now = clock.instant();
        cleanupPeriodically(now);

        String ipKey = normalize(ipAddress, "unknown");
        consume(attemptsByIp, ipKey, maxAttemptsPerIp, now, "Trop de tentatives depuis cette adresse. Réessayez plus tard.");

        String accountKey = normalize(username, "unknown-account");
        Counter failures = failuresByAccount.get(accountKey);
        if (failures != null && !isExpired(failures.windowStart(), now)
                && failures.count() >= maxFailuresPerAccount) {
            throw tooManyAttempts("Trop de tentatives pour ce compte. Réessayez plus tard.");
        }
    }

    public void recordFailure(String username) {
        Instant now = clock.instant();
        String key = normalize(username, "unknown-account");
        if (!failuresByAccount.containsKey(key) && failuresByAccount.size() >= MAX_TRACKED_KEYS) {
            cleanup(now);
            if (failuresByAccount.size() >= MAX_TRACKED_KEYS) {
                return; // The per-IP limit remains active when the bounded account map is full.
            }
        }
        failuresByAccount.compute(key, (ignored, current) -> {
            if (current == null || isExpired(current.windowStart(), now)) {
                return new Counter(now, 1);
            }
            return new Counter(current.windowStart(), current.count() + 1);
        });
    }

    public void recordSuccess(String username) {
        failuresByAccount.remove(normalize(username, "unknown-account"));
    }

    /** Reserves one notification window per account to prevent repeated login emails. */
    public boolean claimLoginNotification(String username) {
        Instant now = clock.instant();
        String key = normalize(username, "unknown-account");
        if (!notificationTimes.containsKey(key) && notificationTimes.size() >= MAX_TRACKED_KEYS) {
            cleanup(now);
            if (notificationTimes.size() >= MAX_TRACKED_KEYS) {
                return false;
            }
        }

        AtomicBoolean claimed = new AtomicBoolean();
        notificationTimes.compute(key, (ignored, lastSent) -> {
            if (lastSent == null || !now.isBefore(lastSent.plus(NOTIFICATION_COOLDOWN))) {
                claimed.set(true);
                return now;
            }
            return lastSent;
        });
        return claimed.get();
    }

    private void consume(ConcurrentHashMap<String, Counter> counters, String key, int limit,
            Instant now, String message) {
        if (!counters.containsKey(key) && counters.size() >= MAX_TRACKED_KEYS) {
            cleanup(now);
            if (counters.size() >= MAX_TRACKED_KEYS) {
                throw tooManyAttempts(message);
            }
        }

        AtomicReference<Counter> blocked = new AtomicReference<>();
        counters.compute(key, (ignored, current) -> {
            if (current == null || isExpired(current.windowStart(), now)) {
                return new Counter(now, 1);
            }
            if (current.count() >= limit) {
                blocked.set(current);
                return current;
            }
            return new Counter(current.windowStart(), current.count() + 1);
        });
        if (blocked.get() != null) {
            throw tooManyAttempts(message);
        }
    }

    private void cleanupPeriodically(Instant now) {
        if (operations.incrementAndGet() % 256 == 0) {
            cleanup(now);
        }
    }

    private void cleanup(Instant now) {
        attemptsByIp.entrySet().removeIf(entry -> isExpired(entry.getValue().windowStart(), now));
        failuresByAccount.entrySet().removeIf(entry -> isExpired(entry.getValue().windowStart(), now));
        notificationTimes.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().plus(NOTIFICATION_COOLDOWN)));
    }

    private boolean isExpired(Instant startedAt, Instant now) {
        return !now.isBefore(startedAt.plus(attemptWindow));
    }

    private String normalize(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private ResponseStatusException tooManyAttempts(String message) {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, message);
    }

    private record Counter(Instant windowStart, int count) {}
}
