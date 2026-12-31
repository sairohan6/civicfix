package com.civicfix.issue.domain;

import com.civicfix.issue.data.CivicIssueRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/** Keeps the stored scores current: after every change, and regularly because age moves on its own. */
@Service
public class PriorityService {

    private static final int BATCH = 200;

    private final CivicIssueRepository issues;
    private final ReporterCounts reporters;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PriorityService(
            CivicIssueRepository issues, ReporterCounts reporters, TransactionTemplate transaction, Clock clock) {
        this.issues = issues;
        this.reporters = reporters;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Runs as the last step of the transaction that made the change. By then a merge has moved its
     * reports, and if anything fails the old score stays together with the old data.
     */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    void onChange(IssueChanged event) {
        score(List.of(event.issueId()));
    }

    /**
     * Also runs at startup. Issues that someone is changing right now are skipped, because that change
     * calculates the score itself.
     */
    @Scheduled(fixedRateString = "${civicfix.priority.interval}")
    public void recalculateOpen() {
        long after = 0;
        while (true) {
            long from = after;
            List<Long> ids = transaction.execute(tx -> {
                List<Long> batch = issues.lockOpenAfter(from, BATCH);
                score(batch);
                return batch;
            });
            if (ids.isEmpty()) {
                return;
            }
            after = ids.getLast();
        }
    }

    private void score(List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Long> people = reporters.countReporters(ids);
        Instant now = clock.instant();
        for (CivicIssue issue : issues.findWithCategory(ids)) {
            issue.updatePriority(people.getOrDefault(issue.getId(), 0L), now);
        }
    }
}
