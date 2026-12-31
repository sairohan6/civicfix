package com.civicfix.verification.domain;

import java.time.Instant;

/**
 * The state of the vote on one attempt.
 *
 * @param voters distinct reporters who are citizens. Staff may report problems but not judge the work,
 *     so counting them would put a majority out of reach.
 */
public record VoteCount(int confirmed, int voters, Instant closesAt) {

    /** More than half, so exactly half is not enough. */
    public boolean isMajority() {
        return confirmed * 2 > voters;
    }
}
