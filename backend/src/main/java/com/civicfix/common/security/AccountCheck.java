package com.civicfix.common.security;

/** Asked on every request with an access token, so that disabling an account works at once. */
public interface AccountCheck {

    /** False if the account is disabled or this session was ended, for example by a new password. */
    boolean isCurrent(long userId, long sessionVersion);
}
