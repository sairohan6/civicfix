package com.civicfix.issue.domain;

import java.util.Set;

public enum IssueStatus {
    REPORTED,
    UNDER_REVIEW,
    ASSIGNED,
    IN_PROGRESS,
    RESOLVED,
    CLOSED,
    REJECTED;

    /** Work is not finished yet, so another report of the same problem belongs to the issue. */
    public static final Set<IssueStatus> OPEN = Set.of(REPORTED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS);
}
