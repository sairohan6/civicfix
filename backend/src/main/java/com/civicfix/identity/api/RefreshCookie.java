package com.civicfix.identity.api;

import com.civicfix.common.security.AuthProperties;
import com.civicfix.identity.domain.Session;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
class RefreshCookie {

    static final String NAME = "civicfix_refresh";

    private final AuthProperties properties;

    RefreshCookie(AuthProperties properties) {
        this.properties = properties;
    }

    ResponseEntity<SessionResponse> respond(Session session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), properties.refreshTokenTtl()))
                .body(SessionResponse.from(session));
    }

    String expired() {
        return cookie("", Duration.ZERO);
    }

    /** The path limits the cookie to the auth endpoints, the only ones that read it. */
    private static String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build().toString();
    }
}
