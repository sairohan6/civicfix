package com.civicfix.issue.domain;

/**
 * An issue got a new status. Sent inside the transaction that changes it, before reports are moved or a
 * task ends, so a listener still sees who was involved.
 *
 * @param from null for a new issue
 * @param actorId null if the system acted
 */
public record IssueMoved(
        long issueId,
        long departmentId,
        IssueStatus from,
        IssueStatus to,
        ClosureReason closureReason,
        Long mergedIntoId,
        Long actorId) {}
