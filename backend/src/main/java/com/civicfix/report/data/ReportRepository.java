package com.civicfix.report.data;

import com.civicfix.report.domain.Report;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, Long> {

    Optional<Report> findByReporterIdAndIdempotencyKey(Long reporterId, UUID idempotencyKey);

    long countByReporterIdAndCreatedAtAfter(Long reporterId, Instant after);

    Page<Report> findByReporterId(Long reporterId, Pageable pageable);
}
