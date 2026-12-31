package com.civicfix.issue.domain;

/** A new issue that appeared where another one was just marked as fixed. The fix may have failed. */
public record FailedFixHint(long newIssueId, long resolvedIssueId) {}
