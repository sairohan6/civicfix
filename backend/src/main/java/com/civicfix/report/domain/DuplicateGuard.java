package com.civicfix.report.domain;

import java.util.Set;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stops two people who report the same new problem at the same moment from opening two issues.
 *
 * <p>UNFINISHED: {@link #check} does nothing yet, so that race is still open. DuplicateGuardTest
 * specifies it, and stays on the branch duplicate-guard until it passes.
 */
@Component
class DuplicateGuard {

    private final NearbyIssues nearby;

    DuplicateGuard(NearbyIssues nearby) {
        this.nearby = nearby;
    }

    /**
     * Called by {@link ReportWriter} inside the submission transaction, just before a new issue is
     * opened. When this method returns normally, the caller inserts the issue and commits.
     *
     * <p>It must guarantee that:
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
        // TODO(you): the duplicate-locking logic goes here. See DESIGN.md sections 6 and 10.
    }
}
