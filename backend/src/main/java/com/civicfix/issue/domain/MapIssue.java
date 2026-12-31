package com.civicfix.issue.domain;

import java.time.Instant;

public record MapIssue(
        long id,
        String category,
        IssueStatus status,
        ClosureReason closureReason,
        double latitude,
        double longitude,
        Instant createdAt,
        int resolutionRound) {}
