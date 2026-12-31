package com.civicfix.issue.domain;

import static com.civicfix.issue.domain.IssueStatus.ASSIGNED;
import static com.civicfix.issue.domain.IssueStatus.CLOSED;
import static com.civicfix.issue.domain.IssueStatus.IN_PROGRESS;
import static com.civicfix.issue.domain.IssueStatus.REJECTED;
import static com.civicfix.issue.domain.IssueStatus.REPORTED;
import static com.civicfix.issue.domain.IssueStatus.RESOLVED;
import static com.civicfix.issue.domain.IssueStatus.UNDER_REVIEW;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * The lifecycle rules: what may be done to an issue in which status, by whom, and where that leads.
 * Anything not listed is forbidden.
 */
public enum IssueAction {
    /** Accept a new issue, change a review, or reconsider a rejection. */
    REVIEW(Actor.ADMIN, UNDER_REVIEW, REPORTED, UNDER_REVIEW, REJECTED),
    REJECT(Actor.ADMIN, REJECTED, UNDER_REVIEW),
    /** After UNDER_REVIEW it hands the task to someone else, also when work has begun. */
    ASSIGN(Actor.ADMIN, ASSIGNED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS),
    /** Another department takes over before the work is finished, and looks at the issue afresh. */
    TRANSFER(Actor.ADMIN, UNDER_REVIEW, IssueStatus.OPEN.toArray(IssueStatus[]::new)),
    /** Both issues must be in one of these. The absorbed one closes and the other keeps its status. */
    MERGE(Actor.ADMIN, CLOSED, IssueStatus.OPEN.toArray(IssueStatus[]::new)),
    START(Actor.WORKER, IN_PROGRESS, ASSIGNED),
    RESOLVE(Actor.WORKER, RESOLVED, IN_PROGRESS),
    /** More than half of the reporters have confirmed the fix. */
    VERIFY(Actor.REPORTER, CLOSED, RESOLVED),
    /** One reporter with a photo is enough. */
    DISPUTE(Actor.REPORTER, UNDER_REVIEW, RESOLVED),
    /** The confirmation window ended without a majority. */
    EXPIRE(Actor.SYSTEM, CLOSED, RESOLVED);

    public enum Actor { ADMIN, WORKER, REPORTER, SYSTEM }

    private final Actor actor;
    private final IssueStatus to;
    private final Set<IssueStatus> from;

    IssueAction(Actor actor, IssueStatus to, IssueStatus... from) {
        this.actor = actor;
        this.to = to;
        this.from = EnumSet.copyOf(Arrays.asList(from));
    }

    public Actor actor() {
        return actor;
    }

    public IssueStatus to() {
        return to;
    }

    public boolean allowedFrom(IssueStatus status) {
        return from.contains(status);
    }

    public static Set<IssueAction> allowedFor(Actor actor, IssueStatus status) {
        Set<IssueAction> allowed = EnumSet.noneOf(IssueAction.class);
        for (IssueAction action : values()) {
            if (action.actor == actor && action.allowedFrom(status)) {
                allowed.add(action);
            }
        }
        return allowed;
    }
}
