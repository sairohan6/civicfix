package com.civicfix.identity.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.civicfix.MutableClock;
import com.civicfix.common.errors.TooManyRequestsException;
import com.civicfix.common.security.AuthProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
            new AuthProperties("x".repeat(32), "civicfix", Duration.ofMinutes(15), Duration.ofDays(14),
                    Duration.ofMinutes(15), 3, 5),
            clock);

    @Test
    void blocksTheAccountAfterTheLimitAndRecoversWhenTheWindowEnds() {
        fail("a@x.com", "1.1.1.1", 2);
        assertAllowed("a@x.com", "1.1.1.1");
        fail("a@x.com", "1.1.1.1", 1);
        assertBlocked("a@x.com", "1.1.1.1");

        clock.advance(Duration.ofMinutes(16));
        assertAllowed("a@x.com", "1.1.1.1");
    }

    @Test
    void failuresFromOneAddressDoNotLockTheOwnerOutElsewhere() {
        fail("a@x.com", "1.1.1.1", 3);
        assertAllowed("a@x.com", "2.2.2.2");
    }

    @Test
    void blocksAnAddressThatTriesManyAccounts() {
        for (int i = 0; i < 5; i++) {
            fail("user" + i + "@x.com", "1.1.1.1", 1);
        }
        assertBlocked("another@x.com", "1.1.1.1");
    }

    @Test
    void successClearsTheAccountCount() {
        fail("a@x.com", "1.1.1.1", 2);
        limiter.recordSuccess("a@x.com", "1.1.1.1");
        fail("a@x.com", "1.1.1.1", 2);
        assertAllowed("a@x.com", "1.1.1.1");
    }

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(email, ip);
        }
    }

    private void assertAllowed(String email, String ip) {
        assertThatCode(() -> limiter.check(email, ip)).doesNotThrowAnyException();
    }

    private void assertBlocked(String email, String ip) {
        assertThatThrownBy(() -> limiter.check(email, ip)).isInstanceOf(TooManyRequestsException.class);
    }
}
