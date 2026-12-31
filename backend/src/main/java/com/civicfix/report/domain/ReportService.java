package com.civicfix.report.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.common.errors.TooManyRequestsException;
import com.civicfix.common.paging.Sorting;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueSummary;
import com.civicfix.issue.domain.ReporterCounts;
import com.civicfix.media.domain.ImageService;
import com.civicfix.report.data.ReportRepository;
import com.civicfix.report.data.ReportRepository.ReporterCount;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService implements ReporterCounts {

    private static final int MAX_SEARCH_RESULTS = 2000;

    private final ReportRepository reports;
    private final ReportWriter writer;
    private final IssueService issues;
    private final ImageService images;
    private final ReportProperties properties;
    private final Clock clock;

    ReportService(
            ReportRepository reports,
            ReportWriter writer,
            IssueService issues,
            ImageService images,
            ReportProperties properties,
            Clock clock) {
        this.reports = reports;
        this.writer = writer;
        this.issues = issues;
        this.images = images;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Joins the chosen issue or opens a new one.
     *
     * <p>Not transactional itself, because photos are processed first; see {@link ReportWriter}.
     */
    public Report submit(NewReport input, long reporterId) {
        Optional<Report> earlier = find(input, reporterId);
        if (earlier.isPresent()) {
            return earlier.get();
        }
        checkRate(reporterId);
        if (!issues.categoryExists(input.categoryId())) {
            throw new InvalidFieldException("categoryId", "Choose a category from the list.");
        }
        List<String> photoKeys = images.store(input.photos());
        try {
            return writer.write(input, reporterId, photoKeys);
        } catch (DataIntegrityViolationException | ConflictException e) {
            // The same request may have arrived twice at once. The other copy then holds the unique key,
            // and its new issue even looks like a nearby duplicate of this one.
            return find(input, reporterId).orElseThrow(() -> e);
        }
    }

    public Page<MyReport> mine(long reporterId, Pageable pageable) {
        Page<Report> page = reports.findByReporterId(
                reporterId, Sorting.allowOnly(pageable, Set.of("createdAt")));
        // Two extra queries for the whole page, instead of two for every report on it.
        Map<Long, IssueSummary> summaries =
                issues.summaries(page.stream().map(Report::getIssueId).distinct().toList());
        Map<Long, List<Long>> photos = images.idsByReport(page.stream().map(Report::getId).toList());
        return page.map(r -> new MyReport(
                r, summaries.get(r.getIssueId()), photos.getOrDefault(r.getId(), List.of())));
    }

    /** One person's own reports of an issue. Merging can leave them with more than one. */
    public List<MyReport> mine(long reporterId, long issueId) {
        List<Report> own = reports.findByIssueIdAndReporterIdOrderById(issueId, reporterId);
        if (own.isEmpty()) {
            throw new NotFoundException("Issue not found.");
        }
        IssueSummary issue = issues.summaries(List.of(issueId)).get(issueId);
        Map<Long, List<Long>> photos = images.idsByReport(own.stream().map(Report::getId).toList());
        return own.stream().map(r -> new MyReport(r, issue, photos.getOrDefault(r.getId(), List.of()))).toList();
    }

    /** Issues whose reports contain all of these words. */
    public List<Long> issueIdsWithWords(String text) {
        String words = Arrays.stream(text.split("[^\\p{L}\\p{M}\\p{N}]+")).filter(w -> !w.isEmpty())
                .collect(Collectors.joining(" & "));
        if (words.isEmpty()) {
            return List.of();
        }
        List<Long> found = reports.findIssueIdsWithWords(words + ":*", MAX_SEARCH_RESULTS + 1);
        if (found.size() > MAX_SEARCH_RESULTS) {
            // Better than quietly leaving some out.
            throw new InvalidFieldException("q", "Too many reports match. Add another word.");
        }
        return found;
    }

    /** Different people, by issue. */
    @Override
    public Map<Long, Long> countReporters(Collection<Long> issueIds) {
        return reports.countReporters(issueIds).stream()
                .collect(Collectors.toMap(ReporterCount::getIssueId, ReporterCount::getReporters));
    }

    public List<Report> ofIssue(long issueId) {
        return reports.findByIssueIdOrderByCreatedAtAscIdAsc(issueId);
    }

    public List<Long> reporterIds(long issueId) {
        return reports.findReporterIds(issueId);
    }

    public boolean hasReported(long userId, long issueId) {
        return reports.existsByIssueIdAndReporterId(issueId, userId);
    }

    /** Part of a merge, see ReviewService. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void moveToIssue(long issueId, long targetId) {
        reports.moveToIssue(issueId, targetId);
    }

    private Optional<Report> find(NewReport input, long reporterId) {
        return reports.findByReporterIdAndIdempotencyKey(reporterId, input.idempotencyKey());
    }

    private void checkRate(long reporterId) {
        Duration window = Duration.ofHours(1);
        if (reports.countByReporterIdAndCreatedAtAfter(reporterId, clock.instant().minus(window))
                >= properties.maxPerHour()) {
            throw new TooManyRequestsException(
                    "You have sent many reports in the last hour. Try again later.", window);
        }
    }
}
