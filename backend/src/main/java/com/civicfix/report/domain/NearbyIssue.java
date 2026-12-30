package com.civicfix.report.domain;

import com.civicfix.issue.domain.IssueStatus;
import java.time.Instant;

/** A possible duplicate, as shown to the citizen. Distance only: the exact point stays private. */
public record NearbyIssue(
        long id,
        long categoryId,
        String category,
        IssueStatus status,
        long distanceM,
        Instant reportedAt,
        long reporters,
        boolean reportedByMe) {}
