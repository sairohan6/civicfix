package com.civicfix.identity.domain;

import static com.civicfix.IssueJourney.together;
import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.MutableClock;
import com.civicfix.common.errors.TooManyRequestsException;
import com.civicfix.common.security.AuthProperties;
import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class LoginAttemptLimiterTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private LoginAttemptLimiter limiter;
    private final String email = UUID.randomUUID() + "@x.com";
    private final String ip = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        limiter = create();
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void blocksTheAccountAfterTheLimitAndRecoversWhenTheWindowEnds() {
        assertThat(attempts(3)).isEqualTo(3);
        assertThat(attempts(1)).isZero();

        clock.advance(Duration.ofMinutes(16));
        assertThat(attempts(1)).isEqualTo(1);
    }

    @Test
    void failuresFromOneAddressDoNotLockTheOwnerOutElsewhere() {
        attempts(4);
        assertThat(allowed(limiter, email, "elsewhere-" + ip)).isTrue();
    }

    @Test
    void blocksAnAddressThatTriesManyAccounts() {
        for (int i = 0; i < 5; i++) {
            assertThat(allowed(limiter, i + email, ip)).isTrue();
        }
        assertThat(allowed(limiter, "another" + email, ip)).isFalse();
    }

    @Test
    void aSuccessfulLoginClearsTheAccountAndIsNotHeldAgainstTheAddress() {
        for (int i = 0; i < 12; i++) {
            assertThat(attempts(1)).isEqualTo(1);
            limiter.succeeded(email, ip);
        }
    }

    /** Two limiters stand for two copies of the application, which share only the database. */
    @Test
    void guessesAtTheSameMomentOnTwoServersCannotSlipPast() throws Exception {
        LoginAttemptLimiter other = create();
        Callable<Boolean> here = () -> allowed(limiter, email, ip);
        Callable<Boolean> there = () -> allowed(other, email, ip);

        var answers = together(here, there, here, there, here, there, here, there);

        assertThat(Collections.frequency(answers, true)).isEqualTo(3);
    }

    @Test
    void neitherEmailsNorAddressesAreStored() {
        attempts(1);
        assertThat(jdbc.sql("select count(*) from login_attempt where key like '%@%' or length(key) <> 64")
                .query(Long.class).single()).isZero();
    }

    private LoginAttemptLimiter create() {
        return new LoginAttemptLimiter(jdbc, new AuthProperties("x".repeat(32), "civicfix", Duration.ofMinutes(15),
                Duration.ofDays(14), Duration.ofMinutes(15), 3, 5, 4), clock);
    }

    private int attempts(int times) {
        int passed = 0;
        for (int i = 0; i < times; i++) {
            passed += allowed(limiter, email, ip) ? 1 : 0;
        }
        return passed;
    }

    private static boolean allowed(LoginAttemptLimiter limiter, String email, String ip) {
        try {
            limiter.begin(email, ip);
            return true;
        } catch (TooManyRequestsException e) {
            return false;
        }
    }
}
