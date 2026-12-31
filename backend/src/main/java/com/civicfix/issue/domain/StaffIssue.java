package com.civicfix.issue.domain;

import java.time.Instant;

/** What the issue's admins and its worker see, exact place included. */
public record StaffIssue(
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
        Long mergedIntoId,
        int resolutionRound,
        int reopenCount) {}
