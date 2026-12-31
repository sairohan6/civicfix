package com.civicfix.workforce.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.media.domain.ImageService;
import com.civicfix.media.domain.IssuePhoto;
import com.civicfix.media.domain.RepairLocation;
import com.civicfix.report.domain.ReportService;
import com.civicfix.verification.domain.VerificationService;
import com.civicfix.workforce.data.AssignmentRepository;
import com.civicfix.workforce.domain.TaskDetails.TaskReport;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** A worker's own tasks: the active assignments, and nothing else. */
@Service
public class TaskService {

    private final AssignmentRepository assignments;
    private final AssignmentService assigning;
    private final UserService users;
    private final IssueService issues;
    private final IssueLifecycleService lifecycle;
    private final ReportService reports;
    private final ImageService images;
    private final VerificationService verifications;
    private final TransactionTemplate transaction;

    TaskService(
            AssignmentRepository assignments,
            AssignmentService assigning,
            UserService users,
            IssueService issues,
            IssueLifecycleService lifecycle,
            ReportService reports,
            ImageService images,
            VerificationService verifications,
            TransactionTemplate transaction) {
        this.assignments = assignments;
        this.assigning = assigning;
        this.users = users;
        this.issues = issues;
        this.lifecycle = lifecycle;
        this.reports = reports;
        this.images = images;
        this.verifications = verifications;
        this.transaction = transaction;
    }

    /** The nearest deadline first. */
    @Transactional(readOnly = true)
    public List<StaffIssue> tasks(long userId) {
        users.requireWorker(userId);
        List<Long> ids = assignments.findByWorkerIdAndEndedAtIsNull(userId).stream()
                .map(Assignment::getIssueId).toList();
        return issues.forStaff(ids).stream()
                .sorted(Comparator.comparing(StaffIssue::dueAt).thenComparing(StaffIssue::id)).toList();
    }

    @Transactional(readOnly = true)
    public TaskDetails task(long userId, long issueId) {
        requireOwnTask(userId, issueId);
        Map<Long, List<IssuePhoto>> photos = images.byReport(issueId);
        return new TaskDetails(
                issues.forStaff(List.of(issueId)).getFirst(),
                reports.ofIssue(issueId).stream()
                        .map(r -> new TaskReport(r.getId(), r.getDescription(), r.getCreatedAt(),
                                photos.getOrDefault(r.getId(), List.of()).stream().map(IssuePhoto::id).toList()))
                        .toList(),
                verifications.disputes(issueId));
    }

    @Transactional
    public void start(long userId, long issueId, long version) {
        // If the task is given to someone else right after this check, the version no longer matches.
        requireOwnTask(userId, issueId);
        lifecycle.start(issueId, version, userId);
    }

    /**
     * Hands the repair to the reporters to judge. The worker's part ends here.
     *
     * @param sentFrom null if the browser gave no location, which is allowed
     */
    public void resolve(long userId, long issueId, long version, List<byte[]> photos, SentFrom sentFrom) {
        requireOwnTask(userId, issueId);
        if (photos.isEmpty()) {
            throw new InvalidFieldException("photos", "Add at least one photo of the finished work.");
        }
        RepairLocation location = sentFrom == null ? null : RepairLocation.of(
                (int) Math.round(issues.distance(issueId, sentFrom.latitude(), sentFrom.longitude())),
                (int) Math.ceil(sentFrom.accuracyM()));
        List<String> keys = images.store(photos);
        transaction.executeWithoutResult(tx -> {
            requireOwnTask(userId, issueId);
            int round = lifecycle.resolve(issueId, version, userId);
            images.attachRepair(keys, issueId, userId, round, location);
            assigning.endActive(issueId);
        });
    }

    private void requireOwnTask(long userId, long issueId) {
        users.requireWorker(userId);
        if (!assignments.existsByIssueIdAndWorkerIdAndEndedAtIsNull(issueId, userId)) {
            throw new AccessDeniedException("Not this worker's task");
        }
    }
}
