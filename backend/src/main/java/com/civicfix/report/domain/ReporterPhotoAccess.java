package com.civicfix.report.domain;

import com.civicfix.media.domain.ImageKind;
import com.civicfix.media.domain.PhotoAccess;
import com.civicfix.report.data.ReportRepository;
import org.springframework.stereotype.Component;

/** Reporters judge the fix, so they see its photos. They do not see each other's report photos. */
@Component
class ReporterPhotoAccess implements PhotoAccess {

    private final ReportRepository reports;

    ReporterPhotoAccess(ReportRepository reports) {
        this.reports = reports;
    }

    @Override
    public boolean allows(long userId, long issueId, ImageKind kind) {
        return kind == ImageKind.AFTER && reports.existsByIssueIdAndReporterId(issueId, userId);
    }
}
