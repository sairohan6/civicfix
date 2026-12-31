package com.civicfix.report.data;

import com.civicfix.report.domain.Report;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReportRepository extends JpaRepository<Report, Long> {

    Optional<Report> findByReporterIdAndIdempotencyKey(Long reporterId, UUID idempotencyKey);

    long countByReporterIdAndCreatedAtAfter(Long reporterId, Instant after);

    boolean existsByIssueIdAndReporterId(Long issueId, Long reporterId);

    @Query("""
            select r.issueId as issueId, count(distinct r.reporterId) as reporters
            from Report r where r.issueId in :issueIds group by r.issueId
            """)
    List<ReporterCount> countReporters(Collection<Long> issueIds);

    @Query("select distinct r.issueId from Report r where r.reporterId = :reporterId and r.issueId in :issueIds")
    List<Long> findIssueIdsReportedBy(Long reporterId, Collection<Long> issueIds);

    interface ReporterCount {
        Long getIssueId();
        Long getReporters();
    }

    @Query("select distinct r.reporterId from Report r where r.issueId = :issueId")
    List<Long> findReporterIds(long issueId);

    List<Report> findByIssueIdOrderByCreatedAtAscIdAsc(Long issueId);

    @Modifying
    @Query("update Report r set r.issueId = :targetId where r.issueId = :issueId")
    void moveToIssue(long issueId, long targetId);

    List<Report> findByIssueIdAndReporterIdOrderById(Long issueId, Long reporterId);

    /**
     * Every word must appear; the last one may be unfinished. "Materialized" makes PostgreSQL find the
     * reports first, which uses ix_report_words. Without it, the "limit" led it to read report by report.
     */
    @Query(nativeQuery = true, value = """
            with found as materialized (
              select issue_id from report
              where to_tsvector('simple', description) @@ to_tsquery('simple', :words))
            select distinct issue_id from found limit :limit
            """)
    List<Long> findIssueIdsWithWords(String words, int limit);

    Page<Report> findByReporterId(Long reporterId, Pageable pageable);
}
