package com.civicfix.report.domain;

import com.civicfix.issue.domain.IssueLifecycleService;
import com.civicfix.media.domain.ImageService;
import com.civicfix.report.data.ReportRepository;
import java.time.Clock;
import java.util.List;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The submission transaction: issue, history, report and photo rows, or none of them. It is a separate
 * bean because {@code @Transactional} does not apply when a class calls its own method.
 */
@Component
class ReportWriter {

    private static final GeometryFactory WGS84 = new GeometryFactory(new PrecisionModel(), 4326);

    private final IssueLifecycleService lifecycle;
    private final ReportRepository reports;
    private final ImageService images;
    private final Clock clock;

    ReportWriter(IssueLifecycleService lifecycle, ReportRepository reports, ImageService images, Clock clock) {
        this.lifecycle = lifecycle;
        this.reports = reports;
        this.images = images;
        this.clock = clock;
    }

    @Transactional
    Report write(NewReport input, long reporterId, List<String> photoKeys) {
        Point location = WGS84.createPoint(new Coordinate(input.longitude(), input.latitude()));
        long issueId = lifecycle.open(input.categoryId(), location, reporterId);
        Report report = reports.save(new Report(issueId, reporterId, input, location, clock.instant()));
        images.attachToReport(photoKeys, issueId, report.getId(), reporterId);
        return report;
    }
}
