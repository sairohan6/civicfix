package com.civicfix.issue.domain;

/** An issue now belongs to another department. Sent inside the transaction that moves it. */
public record IssueTransferred(long issueId, long departmentId, long actorId) {}
