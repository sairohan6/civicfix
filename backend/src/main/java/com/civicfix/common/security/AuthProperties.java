package com.civicfix.common.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("civicfix.auth")
public record AuthProperties(
        String jwtSecret,
        String issuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Duration loginWindow,
        int maxFailuresPerAccount,
        int maxFailuresPerIp,
        int maxRegistrationsPerIp) {

    public AuthProperties {
        // HS256 needs a key at least as long as its 256-bit output. Fail at startup, not at first login.
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes");
        }
    }

    /** Records print every component by default, which would leak the secret into logs. */
    @Override
    public String toString() {
        return "AuthProperties[issuer=" + issuer + "]";
    }
}
