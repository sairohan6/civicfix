package com.civicfix.review.domain;

import com.civicfix.issue.domain.AdminIssue;
import com.civicfix.issue.domain.IssueAction;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.TimelineEntry;
import com.civicfix.media.domain.ReportPhoto;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Everything on the admin's issue page. Reports come without names: the decision does not need them. */
public record IssueDetails(
        AdminIssue issue,
        Set<IssueAction> actions,
        String worker,
        long reporters,
        List<ReportView> reports,
        List<TimelineEntry> timeline,
        List<MergeTarget> mergeTargets,
        List<WorkerOption> workers) {

    public record ReportView(long id, String description, Instant createdAt, List<ReportPhoto> photos) {}

    public record MergeTarget(
            long id, String category, IssueStatus status, long distanceM, Instant createdAt, long reporters) {}

    public record WorkerOption(long id, String fullName, long activeTasks) {}
}
