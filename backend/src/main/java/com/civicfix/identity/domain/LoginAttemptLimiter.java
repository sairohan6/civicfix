package com.civicfix.identity.domain;

import com.civicfix.common.Hashes;
import com.civicfix.common.errors.TooManyRequestsException;
import com.civicfix.common.security.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Limits failed logins in a fixed window, per IP and per account from that IP. Keying the account
 * counter by IP as well means a stranger cannot lock someone out by guessing wrong on purpose.
 *
 * <p>An attempt is counted before the password is checked and taken back if it was right. Checking first
 * and counting later would let many guesses sent at the same moment all pass the check. The counts are
 * in the database, so all copies of the application share them.
 */
@Component
class LoginAttemptLimiter {

    private static final String TOO_MANY_LOGINS = "Too many failed sign-ins. Try again later.";

    private record Window(int failures, Instant endsAt) {}

    private final JdbcClient jdbc;
    private final AuthProperties properties;
    private final Clock clock;

    LoginAttemptLimiter(JdbcClient jdbc, AuthProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    /** Must not run inside a transaction that a wrong password rolls back. */
    void begin(String email, String ip) {
        count(accountKey(email, ip), properties.maxFailuresPerAccount(), TOO_MANY_LOGINS);
        count(ipKey(ip), properties.maxFailuresPerIp(), TOO_MANY_LOGINS);
    }

    /** Counts every try, also with an email that is taken, so nobody can test a list of emails. */
    void beginRegistration(String ip) {
        count(Hashes.sha256("register:" + ip), properties.maxRegistrationsPerIp(),
                "Too many new accounts from this network. Try again later.");
    }

    void succeeded(String email, String ip) {
        jdbc.sql("delete from login_attempt where key = ?").param(accountKey(email, ip)).update();
        jdbc.sql("update login_attempt set failures = failures - 1 where key = ? and failures > 0")
                .param(ipKey(ip)).update();
    }

    @Scheduled(cron = "0 15 * * * *")
    void deleteOld() {
        jdbc.sql("delete from login_attempt where ends_at < ?").param(clock.instant().atOffset(ZoneOffset.UTC)).update();
    }

    /** One statement: PostgreSQL locks the row, so attempts at the same moment get different numbers. */
    private void count(String key, int max, String message) {
        Instant now = clock.instant();
        Window window = jdbc.sql("""
                insert into login_attempt as a (key, failures, ends_at) values (:key, 1, :endsAt)
                on conflict (key) do update set
                  failures = case when a.ends_at <= :now then 1 else a.failures + 1 end,
                  ends_at = case when a.ends_at <= :now then excluded.ends_at else a.ends_at end
                returning failures, ends_at
                """)
                .param("key", key).param("now", now.atOffset(ZoneOffset.UTC))
                .param("endsAt", now.plus(properties.loginWindow()).atOffset(ZoneOffset.UTC))
                .query((row, n) -> new Window(row.getInt(1), row.getTimestamp(2).toInstant())).single();
        if (window.failures() > max) {
            throw new TooManyRequestsException(message, Duration.between(now, window.endsAt()));
        }
    }

    private static String accountKey(String email, String ip) {
        return Hashes.sha256("account:" + ip + ":" + email);
    }

    private static String ipKey(String ip) {
        return Hashes.sha256("ip:" + ip);
    }
}
