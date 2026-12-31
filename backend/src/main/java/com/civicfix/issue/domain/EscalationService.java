package com.civicfix.issue.domain;

import com.civicfix.issue.data.CivicIssueRepository;
import com.civicfix.issue.data.CivicIssueRepository.OverdueRow;
import com.civicfix.issue.data.EscalationRepository;
import com.civicfix.issue.data.EscalationRepository.LevelRow;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tells someone higher up when an issue is stuck: the department admin when the deadline passes, and
 * the super admin at twice the time allowed or when a repair keeps failing.
 *
 * <p>Two things make it safe to run the job twice at once. {@code SKIP LOCKED} gives the runs different
 * issues, and the table's unique key lets only one of them record an escalation. Only the run that
 * recorded it sends the event, so nobody is told twice.
 */
@Service
public class EscalationService {

    private static final Logger log = LoggerFactory.getLogger(EscalationService.class);
    private static final int BATCH = 50;

    /** One failed repair can be bad luck. */
    private static final int REPEATED_FAILURE = 2;

    private final CivicIssueRepository issues;
    private final EscalationRepository escalations;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    EscalationService(
            CivicIssueRepository issues,
            EscalationRepository escalations,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            Clock clock) {
        this.issues = issues;
        this.escalations = escalations;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Scheduled(cron = "${civicfix.escalation.cron}")
    public void escalateOverdue() {
        for (EscalationLevel level : EscalationLevel.values()) {
            int found;
            do {
                found = transaction.execute(tx -> escalateBatch(level));
            } while (found == BATCH);
        }
    }

    private int escalateBatch(EscalationLevel level) {
        List<OverdueRow> overdue = issues.lockOverdue(clock.instant(), level.number(), BATCH);
        for (OverdueRow issue : overdue) {
            raise(issue.getId(), issue.getDepartmentId(), issue.getReopenCount(), level, EscalationReason.OVERDUE);
        }
        return overdue.size();
    }

    /** Part of a dispute, which has already counted the reopening. */
    void reopened(CivicIssue issue) {
        if (issue.getReopenCount() >= REPEATED_FAILURE) {
            raise(issue.getId(), issue.getDepartmentId(), issue.getReopenCount(),
                    EscalationLevel.SUPER_ADMIN, EscalationReason.REOPENED);
        }
    }

    private void raise(
            long issueId, long departmentId, int round, EscalationLevel level, EscalationReason reason) {
        if (escalations.insertIfNew(issueId, round, level.number(), reason.name(), clock.instant()) == 1) {
            events.publishEvent(new IssueEscalated(issueId, departmentId, level, reason));
            events.publishEvent(new IssueChanged(issueId));
            log.info("Escalated issue {} to level {}: {}", issueId, level.number(), reason);
        }
    }

    public List<EscalationEntry> ofIssue(long issueId) {
        return escalations.findByIssueIdOrderByCreatedAtAscIdAsc(issueId).stream().map(Escalation::toEntry).toList();
    }

    /** The highest level that was told about the current deadline, by issue. */
    public Map<Long, Integer> currentLevels(Collection<Long> issueIds) {
        return escalations.findCurrentLevels(issueIds).stream()
                .collect(Collectors.toMap(LevelRow::getIssueId, LevelRow::getLevel));
    }
}
