package com.civicfix.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class AuthPropertiesTest {

    @Test
    void rejectsAShortOrMissingSecret() {
        assertThatThrownBy(() -> with("short")).hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> with(null)).hasMessageContaining("32 bytes");
    }

    @Test
    void neverPrintsTheSecret() {
        String secret = "a-perfectly-long-secret-value-1234567";
        assertThat(with(secret).toString()).doesNotContain(secret);
    }

    private static AuthProperties with(String secret) {
        Duration d = Duration.ofMinutes(15);
        return new AuthProperties(secret, "civicfix", d, d, d, 5, 50, 20);
    }
}
