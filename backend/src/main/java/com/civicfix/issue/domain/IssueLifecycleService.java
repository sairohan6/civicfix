package com.civicfix.issue.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.identity.domain.Admin;
import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import com.civicfix.issue.data.StatusHistoryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Clock;
import java.time.Instant;
import org.locationtech.jts.geom.Point;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that sets an issue's status, always together with its history row. The rules are in
 * {@link IssueAction}.
 *
 * <p>Every method is MANDATORY: a status change is always part of something larger, such as moving
 * reports or handing out a task, and must not be saved without it.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class IssueLifecycleService {

    private final CategoryRepository categories;
    private final CivicIssueRepository issues;
    private final StatusHistoryRepository history;
    private final EntityManager entities;
    private final Clock clock;

    IssueLifecycleService(
            CategoryRepository categories,
            CivicIssueRepository issues,
            StatusHistoryRepository history,
            EntityManager entities,
            Clock clock) {
        this.categories = categories;
        this.issues = issues;
        this.history = history;
        this.entities = entities;
        this.clock = clock;
    }

    public long open(long categoryId, Point location, long reporterId) {
        Instant now = clock.instant();
        Category category = categories.findById(categoryId).orElseThrow();
        CivicIssue issue = issues.save(new CivicIssue(category, location, now));
        history.save(new StatusHistory(issue.getId(), null, IssueStatus.REPORTED, reporterId, null, now));
        return issue.getId();
    }

    public void review(Admin admin, long issueId, long version, int severity) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.REVIEW);
        issue.setSeverity(severity);
        if (issue.getStatus() != IssueStatus.UNDER_REVIEW) {
            move(issue, IssueAction.REVIEW, admin, null);
        }
    }

    public void reject(Admin admin, long issueId, long version, String reason) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.REJECT);
        move(issue, IssueAction.REJECT, admin, reason);
    }

    /** Returns the issue's department, which the worker must belong to. */
    public long assign(Admin admin, long issueId, long version) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.ASSIGN);
        boolean again = issue.getStatus() == IssueStatus.ASSIGNED;
        move(issue, IssueAction.ASSIGN, admin, again ? "Given to a different worker." : null);
        return issue.getDepartmentId();
    }

    /** Closes the issue in favour of the target. The caller moves its reports, photos and task. */
    public void merge(Admin admin, long issueId, long version, long targetId) {
        if (issueId == targetId) {
            throw new InvalidFieldException("targetIssueId", "Choose a different issue.");
        }
        // Always lock the lower id first. Two opposite merges would otherwise wait for each other forever.
        lock(Math.min(issueId, targetId));
        lock(Math.max(issueId, targetId));

        CivicIssue issue = begin(admin, issueId, version, IssueAction.MERGE);
        CivicIssue target = lock(targetId);
        checkAccess(admin, target);
        checkAllowed(IssueAction.MERGE, target);
        // The target gains reports and photos, so a screen that still shows the old ones is outdated.
        entities.lock(target, LockModeType.PESSIMISTIC_FORCE_INCREMENT);

        issue.mergeInto(target, clock.instant());
        move(issue, IssueAction.MERGE, admin, "Merged into issue #" + targetId + ".");
        note(target, admin, "Issue #" + issueId + " was merged into this one.");
    }

    /**
     * What every admin action does first: hold the row, then check department, version and status. The
     * version is the one the admin was looking at, so acting on an outdated screen is refused. The
     * lock makes the second of two simultaneous actions wait and then see the first one's version.
     */
    private CivicIssue begin(Admin admin, long issueId, long version, IssueAction action) {
        CivicIssue issue = lock(issueId);
        checkAccess(admin, issue);
        if (issue.getVersion() != version) {
            throw new ConflictException("Someone else changed this issue. Check what is new, then try again.");
        }
        checkAllowed(action, issue);
        // Counts as a change even if only related rows change, as in a reassignment.
        entities.lock(issue, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return issue;
    }

    private CivicIssue lock(long issueId) {
        return issues.findForUpdate(issueId).orElseThrow(() -> new NotFoundException("Issue not found."));
    }

    private static void checkAccess(Admin admin, CivicIssue issue) {
        if (!admin.manages(issue.getDepartmentId())) {
            throw new AccessDeniedException("The issue belongs to another department");
        }
    }

    private static void checkAllowed(IssueAction action, CivicIssue issue) {
        if (!action.allowedFrom(issue.getStatus())) {
            throw new ConflictException("Issue #" + issue.getId() + " has a status that does not allow this.");
        }
    }

    private void move(CivicIssue issue, IssueAction action, Admin admin, String note) {
        IssueStatus from = issue.getStatus();
        issue.setStatus(action.to());
        history.save(new StatusHistory(issue.getId(), from, action.to(), admin.id(), note, clock.instant()));
    }

    private void note(CivicIssue issue, Admin admin, String note) {
        history.save(new StatusHistory(
                issue.getId(), issue.getStatus(), issue.getStatus(), admin.id(), note, clock.instant()));
    }
}
