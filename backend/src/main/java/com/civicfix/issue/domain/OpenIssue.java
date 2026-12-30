package com.civicfix.issue.domain;

import java.time.Instant;

public record OpenIssue(long id, String category, IssueStatus status, double distanceM, Instant createdAt) {}
