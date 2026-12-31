package com.civicfix.issue.domain;

import static com.civicfix.issue.domain.IssueStatus.ASSIGNED;
import static com.civicfix.issue.domain.IssueStatus.CLOSED;
import static com.civicfix.issue.domain.IssueStatus.REJECTED;
import static com.civicfix.issue.domain.IssueStatus.REPORTED;
import static com.civicfix.issue.domain.IssueStatus.UNDER_REVIEW;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * The lifecycle rules: what may be done to an issue in which status, and where that leads. Anything not
 * listed is forbidden. Work, resolution and verification follow in milestone 5.
 */
public enum IssueAction {
    /** Accept a new issue, change a review, or reconsider a rejection. */
    REVIEW(UNDER_REVIEW, REPORTED, UNDER_REVIEW, REJECTED),
    REJECT(REJECTED, UNDER_REVIEW),
    /** From ASSIGNED it hands the task to someone else. */
    ASSIGN(ASSIGNED, UNDER_REVIEW, ASSIGNED),
    /** Both issues must be in one of these. The absorbed one closes and the other keeps its status. */
    MERGE(CLOSED, IssueStatus.OPEN.toArray(IssueStatus[]::new));

    private final IssueStatus to;
    private final Set<IssueStatus> from;

    IssueAction(IssueStatus to, IssueStatus... from) {
        this.to = to;
        this.from = EnumSet.copyOf(Arrays.asList(from));
    }

    public IssueStatus to() {
        return to;
    }

    public boolean allowedFrom(IssueStatus status) {
        return from.contains(status);
    }

    public static Set<IssueAction> allowedIn(IssueStatus status) {
        Set<IssueAction> allowed = EnumSet.noneOf(IssueAction.class);
        for (IssueAction action : values()) {
            if (action.allowedFrom(status)) {
                allowed.add(action);
            }
        }
        return allowed;
    }
}
