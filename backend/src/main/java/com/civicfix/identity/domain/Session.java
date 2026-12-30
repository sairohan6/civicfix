package com.civicfix.identity.domain;

import java.time.Duration;

/** What a successful login or refresh produces. The raw refresh token exists only here and in the cookie. */
public record Session(AppUser user, String accessToken, Duration accessTokenTtl, String refreshToken) {

    @Override
    public String toString() {
        return "Session[userId=" + user.getId() + "]";
    }
}
