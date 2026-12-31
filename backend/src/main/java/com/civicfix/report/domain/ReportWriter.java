package com.civicfix.report.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.issue.domain.IssueChanged;
import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.media.domain.ImageService;
import com.civicfix.report.data.ReportRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.locationtech.jts.geom.Point;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The submission transaction: issue, history, report and photo rows, or none of them. It is a separate
 * bean because {@code @Transactional} does not apply when a class calls its own method.
 */
@Component
class ReportWriter {

    private final IssueLifecycleService lifecycle;
    private final IssueService issues;
    private final NearbyIssues nearby;
    private final DuplicateGuard duplicates;
    private final ReportRepository reports;
    private final ImageService images;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ReportWriter(
            IssueLifecycleService lifecycle,
            IssueService issues,
            NearbyIssues nearby,
            DuplicateGuard duplicates,
            ReportRepository reports,
            ImageService images,
            ApplicationEventPublisher events,
            Clock clock) {
        this.lifecycle = lifecycle;
        this.issues = issues;
        this.nearby = nearby;
        this.duplicates = duplicates;
        this.reports = reports;
        this.images = images;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public Report write(NewReport input, long reporterId, List<String> photoKeys) {
        Point place = Places.of(input.latitude(), input.longitude());
        long issueId = input.joinIssueId() != null
                ? join(input, place, reporterId)
                : open(input, place, reporterId);
        Report report = reports.save(new Report(issueId, reporterId, input, place, clock.instant()));
        images.attachToReport(photoKeys, issueId, report.getId(), reporterId);
        events.publishEvent(new IssueChanged(issueId)); // One more reporter.
        return report;
    }

    private long open(NewReport input, Point place, long reporterId) {
        duplicates.check(input.categoryId(), place, reporterId, input.seenIssueIds());
        return lifecycle.open(input.categoryId(), place, reporterId);
    }

    /**
     * Reporters get to confirm or dispute the fix, so joining needs a real claim: an open issue of the
     * same category within its radius, once per person.
     */
    private long join(NewReport input, Point place, long reporterId) {
        long issueId = input.joinIssueId();
        if (!issues.lockForJoining(issueId, input.categoryId(), place)) {
            throw new ConflictException("That issue can no longer be joined from this place. Choose again.",
                    Map.of("candidates", nearby.find(input.categoryId(), place, reporterId)));
        }
        if (reports.existsByIssueIdAndReporterId(issueId, reporterId)) {
            throw new ConflictException("You have already reported this issue.");
        }
        return issueId;
    }
}
