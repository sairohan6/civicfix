package com.civicfix.report.api;

import com.civicfix.common.paging.PageResponse;
import com.civicfix.common.security.CurrentUser;
import com.civicfix.issue.domain.ClosureReason;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.report.domain.MyReport;
import com.civicfix.report.domain.Report;
import com.civicfix.report.domain.ReportService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
class ReportController {

    record SubmittedResponse(long reportId, long issueId) {}

    record MyReportResponse(
            long id,
            long issueId,
            String category,
            String description,
            IssueStatus status,
            ClosureReason closureReason,
            Instant createdAt,
            double latitude,
            double longitude,
            List<Long> photoIds) {

        static MyReportResponse from(MyReport mine) {
            Report report = mine.report();
            return new MyReportResponse(
                    report.getId(), report.getIssueId(), mine.issue().category(), report.getDescription(),
                    mine.issue().status(), mine.issue().closureReason(), report.getCreatedAt(),
                    report.getLocation().getY(), report.getLocation().getX(), mine.photoIds());
        }
    }

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    SubmittedResponse submit(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @ModelAttribute SubmitReportRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        Report report = reports.submit(request.toDomain(idempotencyKey), CurrentUser.id(jwt));
        return new SubmittedResponse(report.getId(), report.getIssueId());
    }

    /** The caller's own reports of one issue. */
    @GetMapping("/mine/{issueId}")
    List<MyReportResponse> mineOf(@PathVariable long issueId, @AuthenticationPrincipal Jwt jwt) {
        return reports.mine(CurrentUser.id(jwt), issueId).stream().map(MyReportResponse::from).toList();
    }

    @GetMapping("/mine")
    PageResponse<MyReportResponse> mine(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        return PageResponse.from(reports.mine(CurrentUser.id(jwt), pageable), MyReportResponse::from);
    }
}
