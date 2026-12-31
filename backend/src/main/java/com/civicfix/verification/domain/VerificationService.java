package com.civicfix.verification.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.issue.domain.IssueLifecycleService.Awaiting;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.media.domain.ImageKind;
import com.civicfix.media.domain.ImageService;
import com.civicfix.report.domain.ReportService;
import com.civicfix.verification.data.VerificationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Closing has to be earned: the people who reported a problem decide whether it is fixed.
 *
 * <ul>
 *   <li>More than half confirm: closed as verified.
 *   <li>One disputes with a photo: reopened at once.
 *   <li>Neither within the window: closed as not verified, which never counts as success.
 * </ul>
 */
@Service
public class VerificationService {

    private static final Logger log = LoggerFactory.getLogger(VerificationService.class);
    private static final int BATCH = 50;

    private final VerificationRepository votes;
    private final IssueService issues;
    private final IssueLifecycleService lifecycle;
    private final ReportService reports;
    private final UserService users;
    private final ImageService images;
    private final VerificationProperties properties;
    private final TransactionTemplate transaction;
    private final Clock clock;

    VerificationService(
            VerificationRepository votes,
            IssueService issues,
            IssueLifecycleService lifecycle,
            ReportService reports,
            UserService users,
            ImageService images,
            VerificationProperties properties,
            TransactionTemplate transaction,
            Clock clock) {
        this.votes = votes;
        this.issues = issues;
        this.lifecycle = lifecycle;
        this.reports = reports;
        this.users = users;
        this.images = images;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FixToJudge fixToJudge(long userId, long issueId) {
        if (!reports.hasReported(userId, issueId)) {
            throw new NotFoundException("Issue not found.");
        }
        Awaiting issue = issues.awaiting(issueId).orElseThrow(() -> new ConflictException(
                "This issue is no longer waiting for an answer."));
        Boolean mine = votes.findByIssueIdAndResolutionRound(issueId, issue.round()).stream()
                .filter(v -> v.getCitizenId() == userId).map(Verification::isConfirmed).findFirst().orElse(null);
        return new FixToJudge(issue.round(), images.idsOfRound(issueId, ImageKind.AFTER, issue.round()), mine,
                voters(issueId).contains(userId), count(issueId, issue));
    }

    /** The current vote, if the issue is waiting for one. */
    @Transactional(readOnly = true)
    public VoteCount currentVotes(long issueId) {
        return issues.awaiting(issueId).map(issue -> count(issueId, issue)).orElse(null);
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public List<Dispute> disputes(long issueId) {
        Map<Integer, List<Long>> photos = images.idsByRound(issueId, ImageKind.DISPUTE);
        return votes.findByIssueIdAndConfirmedFalseOrderByCreatedAtDescIdDesc(issueId).stream()
                .map(v -> new Dispute(v.getResolutionRound(), v.getComment(), v.getCreatedAt(),
                        photos.getOrDefault(v.getResolutionRound(), List.of())))
                .toList();
    }

    public void confirm(long userId, long issueId, int round) {
        checkVoter(userId, issueId);
        transaction.executeWithoutResult(tx -> {
            Awaiting issue = record(userId, issueId, round, true, null);
            if (count(issueId, issue).isMajority()) {
                lifecycle.verify(issueId, userId);
            }
        });
    }

    /** Not one transaction from start to end, because cleaning photos is slow. See ReportService. */
    public void dispute(long userId, long issueId, int round, String comment, List<byte[]> photos) {
        checkVoter(userId, issueId);
        if (photos.isEmpty()) {
            throw new InvalidFieldException("photos", "Add at least one photo of the problem as it is now.");
        }
        // Only someone who can still answer may put the server to work on photos.
        if (issues.awaiting(issueId).isEmpty()) {
            throw new ConflictException("This issue is no longer waiting for an answer.");
        }
        List<String> keys = images.store(photos);
        transaction.executeWithoutResult(tx -> {
            record(userId, issueId, round, false, comment);
            images.attachToRound(keys, issueId, userId, ImageKind.DISPUTE, round);
            lifecycle.dispute(issueId, userId);
        });
    }

    /**
     * Holds the issue's row until the transaction ends. Votes on one issue are therefore counted one
     * after the other. Without that, two people could vote at the same moment, each see only their own
     * vote, and the issue would stay open although a majority had confirmed.
     */
    private Awaiting record(long userId, long issueId, int round, boolean confirmed, String comment) {
        Awaiting issue = lifecycle.lockAwaiting(issueId, round);
        if (votes.findByIssueIdAndResolutionRound(issueId, round).stream()
                .anyMatch(v -> v.getCitizenId() == userId)) {
            throw new ConflictException("You have already answered for this repair.");
        }
        votes.saveAndFlush(new Verification(issueId, userId, round, confirmed, comment, clock.instant()));
        return issue;
    }

    private void checkVoter(long userId, long issueId) {
        if (!voters(issueId).contains(userId)) {
            throw new AccessDeniedException("Only citizens who reported the issue judge the repair");
        }
    }

    private Set<Long> voters(long issueId) {
        return users.citizensAmong(reports.reporterIds(issueId));
    }

    private VoteCount count(long issueId, Awaiting issue) {
        Set<Long> voters = voters(issueId);
        long confirmed = votes.findByIssueIdAndResolutionRound(issueId, issue.round()).stream()
                .filter(v -> v.isConfirmed() && voters.contains(v.getCitizenId())).count();
        return new VoteCount((int) confirmed, voters.size(), issue.resolvedAt().plus(properties.window()));
    }

    /**
     * Closes issues whose window has ended. Running it twice, or on two servers at once, is harmless:
     * rows held by someone else are skipped, and a closed issue is not found again.
     */
    @Scheduled(cron = "${civicfix.verification.closing-cron}")
    public void closeUnanswered() {
        Instant cutoff = clock.instant().minus(properties.window());
        int total = 0;
        int closed;
        do {
            closed = transaction.execute(tx -> lifecycle.expireResolvedBefore(cutoff, BATCH,
                    "Not enough people confirmed the repair in time."));
            total += closed;
        } while (closed == BATCH);
        if (total > 0) {
            log.info("Closed {} issues as not verified", total);
        }
    }
}
