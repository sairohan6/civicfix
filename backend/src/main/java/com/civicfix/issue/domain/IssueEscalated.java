package com.civicfix.issue.domain;

/** Sent once for each deadline and level, inside the transaction that records it. */
public record IssueEscalated(long issueId, long departmentId, EscalationLevel level, EscalationReason reason) {}
