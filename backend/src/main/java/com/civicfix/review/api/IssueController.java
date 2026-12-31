package com.civicfix.review.api;

import com.civicfix.common.paging.PageResponse;
import com.civicfix.common.security.CurrentUser;
import com.civicfix.common.validation.TextLength;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.QueueFilter;
import com.civicfix.issue.domain.TimelineEntry;
import com.civicfix.review.domain.IssueDetails;
import com.civicfix.review.domain.QueueItem;
import com.civicfix.review.domain.ReviewService;
import com.civicfix.workforce.domain.AssignmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Every action carries the version the admin was looking at. An outdated one is refused with a 409. */
@RestController
@RequestMapping("/api/v1/issues")
class IssueController {

    record ReviewRequest(
            @NotNull Long version,
            @NotNull(message = "Choose how serious it is.") @Min(1) @Max(4) Integer severity,
            @NotNull Set<@NotNull Long> approvedPhotoIds) {}

    record PhotosRequest(@NotNull Long version, @NotNull Set<@NotNull Long> approvedPhotoIds) {}

    record RejectRequest(
            @NotNull Long version,
            @NotNull(message = "Give a reason.")
            @TextLength(min = 5, max = 500, message = "Use 5 to 500 characters.")
            String reason) {}

    record MergeRequest(@NotNull Long version, @NotNull(message = "Choose an issue.") Long targetIssueId) {}

    record TransferRequest(
            @NotNull Long version,
            @NotNull(message = "Choose a department.") Long departmentId,
            @NotNull(message = "Give a reason.")
            @TextLength(min = 5, max = 500, message = "Use 5 to 500 characters.")
            String reason) {}

    record AssignRequest(@NotNull Long version, @NotNull(message = "Choose a worker.") Long workerId) {}

    private final ReviewService reviews;
    private final AssignmentService assignments;

    IssueController(ReviewService reviews, AssignmentService assignments) {
        this.reviews = reviews;
        this.assignments = assignments;
    }

    @GetMapping
    PageResponse<QueueItem> queue(
            @RequestParam(required = false) Set<IssueStatus> status,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer severity,
            @RequestParam(defaultValue = "false") boolean overdue,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "priorityScore", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        Set<IssueStatus> statuses = status == null || status.isEmpty() ? EnumSet.allOf(IssueStatus.class) : status;
        long admin = CurrentUser.id(jwt);
        QueueFilter filter = new QueueFilter(statuses, departmentId, categoryId, severity, overdue,
                q == null || q.isBlank() ? null : reviews.search(admin, q));
        return PageResponse.from(reviews.queue(admin, filter, pageable), Function.identity());
    }

    @GetMapping("/{id}")
    IssueDetails details(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return reviews.details(CurrentUser.id(jwt), id);
    }

    @GetMapping("/{id}/timeline")
    List<TimelineEntry> timeline(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return reviews.timeline(CurrentUser.id(jwt), id);
    }

    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(@PathVariable long id, @Valid @RequestBody ReviewRequest r, @AuthenticationPrincipal Jwt jwt) {
        reviews.review(CurrentUser.id(jwt), id, r.version(), r.severity(), r.approvedPhotoIds());
    }

    @PostMapping("/{id}/photos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approvePhotos(@PathVariable long id, @Valid @RequestBody PhotosRequest r, @AuthenticationPrincipal Jwt jwt) {
        reviews.approvePhotos(CurrentUser.id(jwt), id, r.version(), r.approvedPhotoIds());
    }

    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@PathVariable long id, @Valid @RequestBody RejectRequest r, @AuthenticationPrincipal Jwt jwt) {
        reviews.reject(CurrentUser.id(jwt), id, r.version(), r.reason().strip());
    }

    @PostMapping("/{id}/merge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void merge(@PathVariable long id, @Valid @RequestBody MergeRequest r, @AuthenticationPrincipal Jwt jwt) {
        reviews.merge(CurrentUser.id(jwt), id, r.version(), r.targetIssueId());
    }

    @PostMapping("/{id}/transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void transfer(@PathVariable long id, @Valid @RequestBody TransferRequest r, @AuthenticationPrincipal Jwt jwt) {
        reviews.transfer(CurrentUser.id(jwt), id, r.version(), r.departmentId(), r.reason().strip());
    }

    @PostMapping("/{id}/assign")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(@PathVariable long id, @Valid @RequestBody AssignRequest r, @AuthenticationPrincipal Jwt jwt) {
        assignments.assign(CurrentUser.id(jwt), id, r.version(), r.workerId());
    }
}
