package com.civicfix.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

public final class CurrentUser {

    /** Claim in the access token, compared with the account on every request. */
    public static final String SESSION_VERSION = "ver";

    private CurrentUser() {}

    public static long id(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
