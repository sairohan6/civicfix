package com.civicfix.issue.domain;

import java.time.Instant;

/** What an admin of the issue's department sees, exact place included. */
public record AdminIssue(
        long id,
        long version,
        String category,
        long departmentId,
        IssueStatus status,
        ClosureReason closureReason,
        int severity,
        double latitude,
        double longitude,
        Instant createdAt,
        Instant dueAt,
        boolean overdue,
        Long mergedIntoId) {}
