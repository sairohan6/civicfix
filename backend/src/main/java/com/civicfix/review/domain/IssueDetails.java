package com.civicfix.review.domain;

import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.issue.domain.EscalationEntry;
import com.civicfix.issue.domain.IssueAction;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.TimelineEntry;
import com.civicfix.media.domain.IssuePhoto;
import com.civicfix.media.domain.RepairLocation;
import com.civicfix.verification.domain.Dispute;
import com.civicfix.verification.domain.VoteCount;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Everything on the admin's issue page. Reports come without names: the decision does not need them. */
public record IssueDetails(
        StaffIssue issue,
        Set<IssueAction> actions,
        String worker,
        long reporters,
        List<ReportView> reports,
        List<TimelineEntry> timeline,
        List<MergeTarget> mergeTargets,
        List<WorkerOption> workers,
        List<IssuePhoto> afterPhotos,
        VoteCount votes,
        List<Dispute> disputes,
        List<Long> mayBeFailedFixOf,
        List<Long> newReportsNearby,
        List<EscalationEntry> escalations,
        RepairLocation repairLocation) {

    public record ReportView(long id, String description, Instant createdAt, List<IssuePhoto> photos) {}

    public record MergeTarget(
            long id, String category, IssueStatus status, long distanceM, Instant createdAt, long reporters) {}

    public record WorkerOption(long id, String fullName, long activeTasks) {}
}
