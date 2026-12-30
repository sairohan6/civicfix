package com.civicfix.report.domain;

import java.util.List;
import java.util.Set;
import org.locationtech.jts.geom.Point;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stops two people who report the same new problem at the same moment from opening two issues.
 *
 * <p>The lock is PostgreSQL's, not Java's, because it has to last until the transaction ends and has to
 * work when more than one copy of the application is running.
 */
@Component
class DuplicateGuard {

    /** Advisory locks are just numbers. This one keeps ours apart from any other use of them. */
    private static final int LOCK_SPACE = 1;

    private final NearbyIssues nearby;
    private final JdbcClient jdbc;

    DuplicateGuard(NearbyIssues nearby, JdbcClient jdbc) {
        this.nearby = nearby;
        this.jdbc = jdbc;
    }

    /**
     * Called by {@link ReportWriter} inside the submission transaction, just before a new issue is
     * opened. When this method returns normally, the caller inserts the issue and commits.
     *
     * <p>It guarantees that:
     *
     * <ol>
     *   <li>Of several submissions in one category, only one at a time gets past this method, and the
     *       next one gets past only after the first has committed or rolled back.
     *   <li>If an open issue is nearby that the citizen has not seen, it throws
     *       {@link PossibleDuplicateException} with every current candidate, seen ones included.
     *   <li>If there are no candidates, or the citizen has seen all of them, it returns normally.
     *   <li>Submissions in different categories never wait for each other.
     *   <li>Nothing needs cleaning up by hand, whether the transaction commits, fails or the
     *       application crashes.
     * </ol>
     *
     * @param seenIssueIds candidates the citizen was shown and said are a different problem
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void check(long categoryId, Point place, long reporterId, Set<Long> seenIssueIds) {
        // Waits here while another submission in this category is open. PostgreSQL releases the lock at
        // commit, rollback or a lost connection, so there is no unlock to forget.
        jdbc.sql("select pg_advisory_xact_lock(?, ?)")
                .params(LOCK_SPACE, Math.toIntExact(categoryId))
                .query(row -> {});

        // Search only after the wait: the submission we waited for may have opened an issue right here.
        List<NearbyIssue> candidates = nearby.find(categoryId, place, reporterId);
        if (candidates.stream().anyMatch(issue -> !seenIssueIds.contains(issue.id()))) {
            throw new PossibleDuplicateException(candidates);
        }
    }
}
