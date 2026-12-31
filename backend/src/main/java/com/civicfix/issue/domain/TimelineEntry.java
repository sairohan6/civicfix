package com.civicfix.issue.domain;

import java.time.Instant;

/** One step in an issue's history. It never says who acted. */
public record TimelineEntry(IssueStatus from, IssueStatus to, String note, Instant at) {}
