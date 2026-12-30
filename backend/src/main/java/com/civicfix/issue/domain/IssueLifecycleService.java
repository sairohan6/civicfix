package com.civicfix.issue.domain;

import com.civicfix.issue.data.CategoryRepository;
import com.civicfix.issue.data.CivicIssueRepository;
import com.civicfix.issue.data.StatusHistoryRepository;
import java.time.Clock;
import java.time.Instant;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that sets an issue's status, always together with its history row.
 *
 * <p>So far it only opens issues. The transition rules arrive with milestones 4 and 5.
 */
@Service
public class IssueLifecycleService {

    private final CategoryRepository categories;
    private final CivicIssueRepository issues;
    private final StatusHistoryRepository history;
    private final Clock clock;

    IssueLifecycleService(
            CategoryRepository categories,
            CivicIssueRepository issues,
            StatusHistoryRepository history,
            Clock clock) {
        this.categories = categories;
        this.issues = issues;
        this.history = history;
        this.clock = clock;
    }

    /** MANDATORY: an issue without the report that describes it must never be committed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long open(long categoryId, Point location, long reporterId) {
        Instant now = clock.instant();
        Category category = categories.findById(categoryId).orElseThrow();
        CivicIssue issue = issues.save(new CivicIssue(category, location, now));
        history.save(new StatusHistory(issue.getId(), null, IssueStatus.REPORTED, reporterId, null, now));
        return issue.getId();
    }
}
