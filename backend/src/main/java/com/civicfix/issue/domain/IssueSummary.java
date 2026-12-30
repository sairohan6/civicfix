package com.civicfix.issue.domain;

/** What other modules may know about an issue. */
public record IssueSummary(long id, String category, IssueStatus status, ClosureReason closureReason) {}
