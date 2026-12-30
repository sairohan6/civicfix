package com.civicfix.report.domain;

import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.OpenIssue;
import com.civicfix.report.data.ReportRepository;
import com.civicfix.report.data.ReportRepository.ReporterCount;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;

/** Finds open issues that a new report may be about. It only suggests; a person decides. */
@Service
public class NearbyIssues {

    private final IssueService issues;
    private final ReportRepository reports;

    NearbyIssues(IssueService issues, ReportRepository reports) {
        this.issues = issues;
        this.reports = reports;
    }

    /** Only {@code sameCategory} needs an answer before sending; the other group is a hint. */
    public record Groups(List<NearbyIssue> sameCategory, List<NearbyIssue> otherCategories) {}

    public Groups groups(long categoryId, double latitude, double longitude, long userId) {
        Point place = Places.of(latitude, longitude);
        return new Groups(
                find(categoryId, place, userId),
                describe(issues.openNearInOtherCategories(categoryId, place), userId));
    }

    /** Nearest first. Runs in the caller's transaction if there is one. */
    List<NearbyIssue> find(long categoryId, Point place, long userId) {
        return describe(issues.openNear(categoryId, place), userId);
    }

    private List<NearbyIssue> describe(List<OpenIssue> found, long userId) {
        if (found.isEmpty()) {
            return List.of();
        }
        List<Long> ids = found.stream().map(OpenIssue::id).toList();
        Map<Long, Long> reporters = reports.countReporters(ids).stream()
                .collect(Collectors.toMap(ReporterCount::getIssueId, ReporterCount::getReporters));
        Set<Long> mine = new HashSet<>(reports.findIssueIdsReportedBy(userId, ids));
        return found.stream()
                .map(i -> new NearbyIssue(i.id(), i.categoryId(), i.category(), i.status(), Math.round(i.distanceM()),
                        i.createdAt(), reporters.getOrDefault(i.id(), 0L), mine.contains(i.id())))
                .toList();
    }
}
