package com.civicfix.review.domain;

import com.civicfix.common.errors.NotFoundException;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.EscalationService;
import com.civicfix.issue.domain.FailedFixHint;
import com.civicfix.issue.domain.IssueAction;
import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.OpenIssue;
import com.civicfix.issue.domain.QueueFilter;
import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.issue.domain.TimelineEntry;
import com.civicfix.media.domain.ImageService;
import com.civicfix.media.domain.IssuePhoto;
import com.civicfix.media.domain.RepairLocation;
import com.civicfix.report.domain.ReportService;
import com.civicfix.review.domain.IssueDetails.MergeTarget;
import com.civicfix.review.domain.IssueDetails.ReportView;
import com.civicfix.review.domain.IssueDetails.WorkerOption;
import com.civicfix.verification.domain.VerificationService;
import com.civicfix.workforce.domain.AssignmentService;
import com.civicfix.workforce.domain.StaffService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin's desk. It sits above the other modules because these actions touch several of them, and one
 * transaction here keeps them in step.
 */
@Service
public class ReviewService {

    private final UserService users;
    private final IssueService issues;
    private final IssueLifecycleService lifecycle;
    private final ReportService reports;
    private final ImageService images;
    private final AssignmentService assignments;
    private final StaffService staff;
    private final VerificationService verifications;
    private final EscalationService escalations;

    ReviewService(
            UserService users,
            IssueService issues,
            IssueLifecycleService lifecycle,
            ReportService reports,
            ImageService images,
            AssignmentService assignments,
            StaffService staff,
            VerificationService verifications,
            EscalationService escalations) {
        this.users = users;
        this.issues = issues;
        this.lifecycle = lifecycle;
        this.reports = reports;
        this.images = images;
        this.assignments = assignments;
        this.staff = staff;
        this.verifications = verifications;
        this.escalations = escalations;
    }

    @Transactional(readOnly = true)
    public Page<QueueItem> queue(long adminId, QueueFilter filter, Pageable pageable) {
        Page<StaffIssue> page = issues.queue(users.requireAdmin(adminId), filter, pageable);
        List<Long> ids = page.stream().map(StaffIssue::id).toList();
        Map<Long, Long> reporters = reports.countReporters(ids);
        Map<Long, String> workers = assignments.workerNames(ids);
        List<FailedFixHint> hints = issues.failedFixHints(ids);
        Map<Long, Integer> levels = escalations.currentLevels(ids);
        Map<Long, RepairLocation> locations = images.repairLocations(
                page.stream().collect(Collectors.toMap(StaffIssue::id, StaffIssue::resolutionRound)));
        return page.map(i -> new QueueItem(i, reporters.getOrDefault(i.id(), 0L), workers.get(i.id()),
                fixedBefore(hints, i.id()), cameAfter(hints, i.id()), levels.get(i.id()), locations.get(i.id())));
    }

    /** An issue number, with or without "#", or words from its reports. */
    public List<Long> search(long adminId, String text) {
        users.requireAdmin(adminId);
        String number = text.strip().replaceFirst("^#", "");
        return number.matches("\\d{1,18}") ? List.of(Long.parseLong(number)) : reports.issueIdsWithWords(text);
    }

    @Transactional(readOnly = true)
    public IssueDetails details(long adminId, long issueId) {
        Admin admin = users.requireAdmin(adminId);
        StaffIssue issue = issues.forAdmin(admin, issueId);
        Set<IssueAction> actions = IssueAction.allowedFor(IssueAction.Actor.ADMIN, issue.status());
        Map<Long, List<IssuePhoto>> photos = images.byReport(issueId);
        List<FailedFixHint> hints = issues.failedFixHints(List.of(issueId));
        return new IssueDetails(
                issue,
                actions,
                assignments.workerNames(List.of(issueId)).get(issueId),
                reports.countReporters(List.of(issueId)).getOrDefault(issueId, 0L),
                reports.ofIssue(issueId).stream()
                        .map(r -> new ReportView(r.getId(), r.getDescription(), r.getCreatedAt(),
                                photos.getOrDefault(r.getId(), List.of())))
                        .toList(),
                issues.timeline(issueId),
                actions.contains(IssueAction.MERGE) ? mergeTargets(admin, issueId) : List.of(),
                actions.contains(IssueAction.ASSIGN)
                        ? staff.enabledWorkers(issue.departmentId()).stream()
                                .map(w -> new WorkerOption(w.id(), w.fullName(), w.activeTasks())).toList()
                        : List.of(),
                images.afterPhotos(issueId, issue.resolutionRound()),
                verifications.currentVotes(issueId),
                verifications.disputes(issueId),
                fixedBefore(hints, issueId),
                cameAfter(hints, issueId),
                escalations.ofIssue(issueId),
                images.repairLocations(Map.of(issueId, issue.resolutionRound())).get(issueId));
    }

    private static List<Long> fixedBefore(List<FailedFixHint> hints, long issueId) {
        return hints.stream().filter(h -> h.newIssueId() == issueId).map(FailedFixHint::resolvedIssueId).toList();
    }

    private static List<Long> cameAfter(List<FailedFixHint> hints, long issueId) {
        return hints.stream().filter(h -> h.resolvedIssueId() == issueId).map(FailedFixHint::newIssueId).toList();
    }

    /** For the people who reported the issue, and its admins. */
    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(long userId, long issueId) {
        if (!reports.hasReported(userId, issueId) && !issues.canManage(userId, issueId)) {
            throw new NotFoundException("Issue not found.");
        }
        return issues.timeline(issueId);
    }

    @Transactional
    public void review(long adminId, long issueId, long version, int severity, Set<Long> approvedPhotoIds) {
        lifecycle.review(users.requireAdmin(adminId), issueId, version, severity);
        images.approveExactly(issueId, approvedPhotoIds);
    }

    /** Approving photos outside a review, such as those of the finished work. */
    @Transactional
    public void approvePhotos(long adminId, long issueId, long version, Set<Long> approvedPhotoIds) {
        lifecycle.touch(users.requireAdmin(adminId), issueId, version);
        images.approveExactly(issueId, approvedPhotoIds);
    }

    @Transactional
    public void reject(long adminId, long issueId, long version, String reason) {
        lifecycle.reject(users.requireAdmin(adminId), issueId, version, reason);
    }

    @Transactional
    public void transfer(long adminId, long issueId, long version, long departmentId, String reason) {
        Admin admin = users.requireAdmin(adminId);
        String to = staff.departmentName(departmentId);
        lifecycle.transfer(admin, issueId, version, departmentId, "Moved to " + to + ": " + reason);
        assignments.withdraw(issueId);
    }

    /** Nothing is deleted: the reports and their photos move to the target. */
    @Transactional
    public void merge(long adminId, long issueId, long version, long targetId) {
        lifecycle.merge(users.requireAdmin(adminId), issueId, version, targetId);
        reports.moveToIssue(issueId, targetId);
        images.moveReportPhotos(issueId, targetId);
        assignments.withdraw(issueId);
    }

    private List<MergeTarget> mergeTargets(Admin admin, long issueId) {
        List<OpenIssue> around = issues.openAround(admin, issueId);
        Map<Long, Long> reporters = reports.countReporters(around.stream().map(OpenIssue::id).toList());
        return around.stream()
                .map(i -> new MergeTarget(i.id(), i.category(), i.status(), Math.round(i.distanceM()),
                        i.createdAt(), reporters.getOrDefault(i.id(), 0L)))
                .toList();
    }
}
