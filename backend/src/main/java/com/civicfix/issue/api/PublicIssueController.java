package com.civicfix.issue.api;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.issue.domain.ClosureReason;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.MapBox;
import com.civicfix.issue.domain.MapIssue;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public map. No identity, description or photo leaves here: descriptions are free text and can name
 * people, and photos wait for approval.
 */
@RestController
@RequestMapping("/api/v1/public/issues")
class PublicIssueController {

    static final int MAX_ISSUES = 500;

    /** Rejected reports may be spam or abuse, so they are never shown publicly. */
    private static final Set<IssueStatus> VISIBLE = EnumSet.complementOf(EnumSet.of(IssueStatus.REJECTED));

    record PublicIssue(
            long id,
            String category,
            IssueStatus status,
            ClosureReason closureReason,
            double latitude,
            double longitude,
            Instant reportedAt) {

        static PublicIssue from(MapIssue i) {
            return new PublicIssue(i.id(), i.category(), i.status(), i.closureReason(),
                    blur(i.latitude()), blur(i.longitude()), i.createdAt());
        }

        /**
         * Four decimals, about 11 m. An issue starts at the exact point its first reporter sent, and
         * that point is private.
         */
        private static double blur(double degrees) {
            return Math.round(degrees * 10_000) / 10_000.0;
        }
    }

    /** {@code truncated} tells the map to ask people to zoom in. */
    record PublicIssues(List<PublicIssue> items, boolean truncated) {}

    private final IssueService issues;

    PublicIssueController(IssueService issues) {
        this.issues = issues;
    }

    @GetMapping
    PublicIssues inBox(
            @RequestParam String bbox,
            @RequestParam(required = false) Long category,
            @RequestParam(required = false) Set<IssueStatus> status) {
        Set<IssueStatus> wanted = status == null || status.isEmpty() ? VISIBLE : status;
        if (!VISIBLE.containsAll(wanted)) {
            throw new InvalidFieldException("status", "Rejected issues are not public.");
        }
        List<MapIssue> found = issues.inBox(MapBox.parse(bbox), wanted, category, MAX_ISSUES + 1);
        return new PublicIssues(
                found.stream().limit(MAX_ISSUES).map(PublicIssue::from).toList(), found.size() > MAX_ISSUES);
    }
}
