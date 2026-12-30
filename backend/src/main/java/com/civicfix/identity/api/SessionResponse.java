package com.civicfix.identity.api;

import com.civicfix.identity.domain.Session;

record SessionResponse(String accessToken, long expiresInSeconds, UserResponse user) {

    static SessionResponse from(Session session) {
        return new SessionResponse(
                session.accessToken(), session.accessTokenTtl().toSeconds(), UserResponse.from(session.user()));
    }
}
