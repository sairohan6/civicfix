package com.civicfix.publicmap;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.issue.domain.ClosureReason;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.MapBox;
import com.civicfix.issue.domain.MapIssue;
import com.civicfix.media.domain.ImageKind;
import com.civicfix.media.domain.ImageService;
import com.civicfix.media.domain.PublicPhoto;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public map. No identity or description leaves here, since free text can name people, and only photos
 * that an admin approved. It has its own package because it combines issues with their photos.
 */
@RestController
@RequestMapping("/api/v1/public/issues")
class PublicMapController {

    static final int MAX_ISSUES = 500;

    /** Rejected reports may be spam or abuse, so they are never shown publicly. */
    private static final Set<IssueStatus> VISIBLE = EnumSet.complementOf(EnumSet.of(IssueStatus.REJECTED));

    record Photo(long id, boolean afterRepair) {}

    record PublicIssue(
            long id,
            String category,
            IssueStatus status,
            ClosureReason closureReason,
            double latitude,
            double longitude,
            Instant reportedAt,
            List<Photo> photos) {

        static PublicIssue from(MapIssue i, List<PublicPhoto> approved) {
            return new PublicIssue(i.id(), i.category(), i.status(), i.closureReason(),
                    blur(i.latitude()), blur(i.longitude()), i.createdAt(),
                    approved.stream().filter(p -> isCurrent(p, i))
                            .map(p -> new Photo(p.id(), p.kind() == ImageKind.AFTER)).toList());
        }

        /** A photo of a repair that was disputed would show a fix that did not hold. */
        private static boolean isCurrent(PublicPhoto photo, MapIssue issue) {
            boolean repaired = issue.status() == IssueStatus.RESOLVED || issue.status() == IssueStatus.CLOSED;
            return photo.kind() == ImageKind.REPORT
                    || photo.kind() == ImageKind.AFTER && repaired && photo.round() == issue.resolutionRound();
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
    private final ImageService images;

    PublicMapController(IssueService issues, ImageService images) {
        this.issues = issues;
        this.images = images;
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
        List<MapIssue> shown = found.stream().limit(MAX_ISSUES).toList();
        Map<Long, List<PublicPhoto>> photos = images.approved(shown.stream().map(MapIssue::id).toList());
        return new PublicIssues(
                shown.stream().map(i -> PublicIssue.from(i, photos.getOrDefault(i.id(), List.of()))).toList(),
                found.size() > MAX_ISSUES);
    }
}
