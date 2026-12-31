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
import java.util.List;
import org.locationtech.jts.geom.Point;
import org.springframework.context.ApplicationEventPublisher;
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
    private final EscalationService escalations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    IssueLifecycleService(
            CategoryRepository categories,
            CivicIssueRepository issues,
            StatusHistoryRepository history,
            EntityManager entities,
            EscalationService escalations,
            ApplicationEventPublisher events,
            Clock clock) {
        this.categories = categories;
        this.issues = issues;
        this.history = history;
        this.entities = entities;
        this.escalations = escalations;
        this.events = events;
        this.clock = clock;
    }

    public long open(long categoryId, Point location, long reporterId) {
        Instant now = clock.instant();
        Category category = categories.findById(categoryId).orElseThrow();
        CivicIssue issue = issues.save(new CivicIssue(category, location, now));
        history.save(new StatusHistory(issue.getId(), null, IssueStatus.REPORTED, reporterId, null, now));
        announce(issue, null, reporterId);
        return issue.getId();
    }

    public void review(Admin admin, long issueId, long version, int severity) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.REVIEW);
        issue.setSeverity(severity);
        if (issue.getStatus() != IssueStatus.UNDER_REVIEW) {
            move(issue, IssueAction.REVIEW, admin, null);
        }
        events.publishEvent(new IssueChanged(issueId)); // The severity may be the only change.
    }

    public void reject(Admin admin, long issueId, long version, String reason) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.REJECT);
        move(issue, IssueAction.REJECT, admin, reason);
    }

    /** Returns the issue's department, which the worker must belong to. */
    public long assign(Admin admin, long issueId, long version) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.ASSIGN);
        boolean again = issue.getStatus() != IssueStatus.UNDER_REVIEW;
        move(issue, IssueAction.ASSIGN, admin, again ? "Given to a different worker." : null);
        return issue.getDepartmentId();
    }

    /** Hands the issue to another department. The caller ends its task. The deadline stays. */
    public void transfer(Admin admin, long issueId, long version, long departmentId, String note) {
        CivicIssue issue = begin(admin, issueId, version, IssueAction.TRANSFER);
        if (issue.getDepartmentId() == departmentId) {
            throw new InvalidFieldException("departmentId", "The issue already belongs to this department.");
        }
        issue.moveToDepartment(departmentId);
        IssueStatus from = issue.getStatus();
        issue.setStatus(IssueAction.TRANSFER.to());
        history.save(new StatusHistory(issueId, from, issue.getStatus(), admin.id(), note, clock.instant()));
        events.publishEvent(new IssueTransferred(issueId, departmentId, admin.id()));
        events.publishEvent(new IssueChanged(issueId));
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
        events.publishEvent(new IssueChanged(targetId)); // It may have more reporters now.
    }

    /** The photos of an issue may be approved in any status, so this checks everything but the status. */
    public void touch(Admin admin, long issueId, long version) {
        CivicIssue issue = lock(issueId);
        checkAccess(admin, issue);
        checkVersion(issue, version);
        entities.lock(issue, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    /** The caller has checked that it is this worker's task. */
    public void start(long issueId, long version, long workerId) {
        CivicIssue issue = beginWork(issueId, version, IssueAction.START);
        move(issue, IssueAction.START, workerId, null);
    }

    /** Starts a new round of confirmation and returns its number. */
    public int resolve(long issueId, long version, long workerId) {
        CivicIssue issue = beginWork(issueId, version, IssueAction.RESOLVE);
        issue.startRound(clock.instant());
        move(issue, IssueAction.RESOLVE, workerId, null);
        return issue.getResolutionRound();
    }

    /** An issue that waits for its reporters to judge the repair. */
    public record Awaiting(int round, Instant resolvedAt) {}

    /** Holds the row until the transaction ends, so that votes are counted one at a time. */
    public Awaiting lockAwaiting(long issueId, int round) {
        CivicIssue issue = lock(issueId);
        if (issue.getStatus() != IssueStatus.RESOLVED || issue.getResolutionRound() != round) {
            throw new ConflictException("This repair is no longer waiting for an answer.");
        }
        return issue.toAwaiting();
    }

    /** VerificationService has counted a majority. */
    public void verify(long issueId, long reporterId) {
        close(lock(issueId), IssueAction.VERIFY, ClosureReason.CITIZEN_VERIFIED, reporterId, null);
    }

    public void dispute(long issueId, long reporterId) {
        CivicIssue issue = lock(issueId);
        checkAllowed(IssueAction.DISPUTE, issue);
        issue.reopen(clock.instant());
        move(issue, IssueAction.DISPUTE, reporterId, "A reporter says it is not fixed. The issue is open again.");
        escalations.reopened(issue);
    }

    /** Closes at most {@code limit} issues and returns how many. */
    public int expireResolvedBefore(Instant cutoff, int limit, String note) {
        List<Long> ids = issues.lockResolvedBefore(cutoff, limit);
        for (long id : ids) {
            close(lock(id), IssueAction.EXPIRE, ClosureReason.UNVERIFIED, null, note);
        }
        return ids.size();
    }

    private void close(CivicIssue issue, IssueAction action, ClosureReason reason, Long actorId, String note) {
        checkAllowed(action, issue);
        issue.close(reason, clock.instant());
        move(issue, action, actorId, note);
    }

    private CivicIssue beginWork(long issueId, long version, IssueAction action) {
        CivicIssue issue = lock(issueId);
        checkVersion(issue, version);
        checkAllowed(action, issue);
        return issue;
    }

    /**
     * What every admin action does first: hold the row, then check department, version and status. The
     * version is the one the admin was looking at, so acting on an outdated screen is refused. The
     * lock makes the second of two simultaneous actions wait and then see the first one's version.
     */
    private CivicIssue begin(Admin admin, long issueId, long version, IssueAction action) {
        CivicIssue issue = lock(issueId);
        checkAccess(admin, issue);
        checkVersion(issue, version);
        checkAllowed(action, issue);
        // Counts as a change even if only related rows change, as in a reassignment.
        entities.lock(issue, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return issue;
    }

    private CivicIssue lock(long issueId) {
        return issues.findForUpdate(issueId).orElseThrow(() -> new NotFoundException("Issue not found."));
    }

    private static void checkVersion(CivicIssue issue, long version) {
        if (issue.getVersion() != version) {
            throw new ConflictException("Someone else changed this issue. Check what is new, then try again.");
        }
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
        move(issue, action, admin.id(), note);
    }

    /** A null actor means the system acted. */
    private void move(CivicIssue issue, IssueAction action, Long actorId, String note) {
        IssueStatus from = issue.getStatus();
        issue.setStatus(action.to());
        history.save(new StatusHistory(issue.getId(), from, action.to(), actorId, note, clock.instant()));
        announce(issue, from, actorId);
    }

    private void announce(CivicIssue issue, IssueStatus from, Long actorId) {
        events.publishEvent(new IssueMoved(issue.getId(), issue.getDepartmentId(), from, issue.getStatus(),
                issue.getClosureReason(), issue.getMergedIntoId(), actorId));
        events.publishEvent(new IssueChanged(issue.getId()));
    }

    private void note(CivicIssue issue, Admin admin, String note) {
        history.save(new StatusHistory(
                issue.getId(), issue.getStatus(), issue.getStatus(), admin.id(), note, clock.instant()));
    }
}
