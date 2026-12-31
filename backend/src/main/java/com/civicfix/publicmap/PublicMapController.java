package com.civicfix.publicmap;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.issue.domain.ClosureReason;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.MapBox;
import com.civicfix.issue.domain.MapGroup;
import com.civicfix.issue.domain.MapIssue;
import com.civicfix.issue.domain.PublicStep;
import com.civicfix.media.domain.ImageKind;
import com.civicfix.media.domain.ImageService;
import com.civicfix.media.domain.PublicPhoto;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    /** Up to this many, the map shows every issue. Above it, only counts would be honest. */
    static final int MAX_ISSUES = 500;

    /** For the list below a map that shows counts. */
    static final int NEWEST = 20;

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

    record Group(long count, double latitude, double longitude) {

        static Group from(MapGroup g) {
            // Rounded too: the middle of a single issue is its exact place.
            return new Group(g.count(), PublicIssue.blur(g.latitude()), PublicIssue.blur(g.longitude()));
        }
    }

    /**
     * @param items every issue in the box, or only the newest ones if there are groups
     * @param groups empty unless there are too many issues to show one by one
     */
    record PublicIssues(long total, List<PublicIssue> items, List<Group> groups) {}

    /** One issue, for its own page. */
    record PublicDetails(PublicIssue issue, List<PublicStep> steps) {}

    private final IssueService issues;
    private final ImageService images;

    PublicMapController(IssueService issues, ImageService images) {
        this.issues = issues;
        this.images = images;
    }

    @GetMapping("/{id}")
    PublicDetails one(@PathVariable long id) {
        MapIssue issue = issues.publicIssue(id).orElseThrow(() -> new NotFoundException("Issue not found."));
        List<PublicPhoto> photos = images.approved(List.of(id)).getOrDefault(id, List.of());
        return new PublicDetails(PublicIssue.from(issue, photos), issues.publicSteps(id));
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
        MapBox box = MapBox.parse(bbox);
        List<MapIssue> found = issues.inBox(box, wanted, category, MAX_ISSUES + 1);
        List<Group> groups = found.size() <= MAX_ISSUES ? List.of()
                : issues.groupsInBox(box, wanted, category).stream().map(Group::from).toList();
        List<MapIssue> shown = groups.isEmpty() ? found : found.subList(0, NEWEST);
        Map<Long, List<PublicPhoto>> photos = images.approved(shown.stream().map(MapIssue::id).toList());
        return new PublicIssues(
                groups.isEmpty() ? found.size() : groups.stream().mapToLong(Group::count).sum(),
                shown.stream().map(i -> PublicIssue.from(i, photos.getOrDefault(i.id(), List.of()))).toList(),
                groups);
    }
}
