package com.ghaslago.security;

import com.ghaslago.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute force protection (Assignment 3, A1): failed sign-ins are counted per account and per
 * source. After the limit a temporary delay applies, doubling with each further failure.
 * Counters are kept in memory, which is enough for the single server pilot.
 */
@Component
public class LoginThrottle {

    static final int ACCOUNT_LIMIT = 5;
    static final int SOURCE_LIMIT = 20;
    private static final Duration BASE_DELAY = Duration.ofSeconds(30);
    private static final Duration MAX_DELAY = Duration.ofMinutes(15);

    private record Attempts(int failures, Instant blockedUntil) {
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    public void check(String email, String source) {
        checkKey("a:" + email.toLowerCase());
        checkKey("s:" + source);
    }

    private void checkKey(String key) {
        Attempts a = attempts.get(key);
        if (a != null && a.blockedUntil() != null && clock.instant().isBefore(a.blockedUntil())) {
            long seconds = Duration.between(clock.instant(), a.blockedUntil()).toSeconds() + 1;
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "THROTTLED",
                    "Too many failed sign-ins. Try again in " + seconds + " seconds.");
        }
    }

    public void failed(String email, String source) {
        record("a:" + email.toLowerCase(), ACCOUNT_LIMIT);
        record("s:" + source, SOURCE_LIMIT);
    }

    private void record(String key, int limit) {
        attempts.compute(key, (k, old) -> {
            int failures = old == null ? 1 : old.failures() + 1;
            Instant until = null;
            if (failures >= limit) {
                Duration delay = BASE_DELAY.multipliedBy(1L << Math.min(failures - limit, 10));
                until = clock.instant().plus(delay.compareTo(MAX_DELAY) > 0 ? MAX_DELAY : delay);
            }
            return new Attempts(failures, until);
        });
    }

    public void succeeded(String email) {
        attempts.remove("a:" + email.toLowerCase());
    }
}
