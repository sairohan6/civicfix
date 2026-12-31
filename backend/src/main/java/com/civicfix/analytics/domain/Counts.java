package com.civicfix.analytics.domain;

/**
 * Merged and rejected issues are in none of these: they are not separate problems that somebody solved.
 *
 * @param open work is still to be done
 * @param overdue the open ones that are past their deadline
 * @param awaiting repaired, and waiting for the reporters to judge it
 * @param verified closed because the reporters confirmed the repair
 * @param unverified closed because too few of them answered. Never a success.
 */
public record Counts(long open, long overdue, long awaiting, long verified, long unverified) {

    static final Counts NONE = new Counts(0, 0, 0, 0, 0);

    Counts plus(Counts other) {
        return new Counts(open + other.open, overdue + other.overdue, awaiting + other.awaiting,
                verified + other.verified, unverified + other.unverified);
    }

    /** From 0 to 1, or null if there are too few closed issues for the number to mean anything. */
    Double verifiedRate(int minimum) {
        long closed = verified + unverified;
        return closed < minimum ? null : (double) verified / closed;
    }
}
