package com.civicfix.identity.domain;

import com.civicfix.common.errors.TooManyRequestsException;
import com.civicfix.common.security.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Counts failed logins in a fixed window, per IP and per account from that IP. Keying the account
 * counter by IP as well means a stranger cannot lock someone out by guessing wrong on purpose.
 *
 * <p>Held in memory: correct for the single instance in the MVP, and reset by a restart.
 */
@Component
class LoginAttemptLimiter {

    private static final int PURGE_ABOVE = 10_000;

    private record Window(int failures, Instant endsAt) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AuthProperties properties;
    private final Clock clock;

    LoginAttemptLimiter(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    void check(String email, String ip) {
        checkKey(accountKey(email, ip), properties.maxFailuresPerAccount());
        checkKey(ipKey(ip), properties.maxFailuresPerIp());
    }

    void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        if (windows.size() > PURGE_ABOVE) {
            windows.values().removeIf(w -> !now.isBefore(w.endsAt()));
        }
        increment(accountKey(email, ip), now);
        increment(ipKey(ip), now);
    }

    void recordSuccess(String email, String ip) {
        windows.remove(accountKey(email, ip));
    }

    private void checkKey(String key, int max) {
        Window window = windows.get(key);
        Instant now = clock.instant();
        if (window != null && now.isBefore(window.endsAt()) && window.failures() >= max) {
            throw new TooManyRequestsException(
                    "Too many failed sign-ins. Try again later.", Duration.between(now, window.endsAt()));
        }
    }

    private void increment(String key, Instant now) {
        windows.compute(key, (k, w) -> w == null || !now.isBefore(w.endsAt())
                ? new Window(1, now.plus(properties.loginWindow()))
                : new Window(w.failures() + 1, w.endsAt()));
    }

    private static String accountKey(String email, String ip) {
        return "account:" + ip + ":" + email;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }
}
