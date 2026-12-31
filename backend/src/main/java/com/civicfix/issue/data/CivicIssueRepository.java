package com.civicfix.issue.data;

import com.civicfix.issue.domain.CivicIssue;
import com.civicfix.issue.domain.ClosureReason;
import com.civicfix.issue.domain.IssueStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CivicIssueRepository extends JpaRepository<CivicIssue, Long>, JpaSpecificationExecutor<CivicIssue> {

    // Native queries name their columns like the getters that read them. With "closure_reason" for
    // getClosureReason(), Spring Data still finds the value, but only after an exception for every row,
    // which made the public map five times slower (docs/PERFORMANCE.md).

    // PostGIS points are longitude first. The status list matches IssueStatus.OPEN; a test checks it.
    String POINT = "cast(ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326) as geography)";
    String NEARBY_COLUMNS = "select i.id, i.category_id as categoryId, c.name as category, i.status, "
            + "i.created_at as createdAt, ST_Distance(i.location, " + POINT + ") as distanceM";
    String FROM_OPEN = " from civic_issue i join category c on c.id = i.category_id"
            + " where i.status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')";
    String NEARBY_CONDITION = FROM_OPEN + " and i.category_id = :categoryId"
            + " and ST_DWithin(i.location, " + POINT + ", c.duplicate_radius_m)";

    /** Open issues of the category within that category's own duplicate radius, nearest first. */
    @Query(nativeQuery = true, value = NEARBY_COLUMNS + NEARBY_CONDITION + " order by distanceM, i.id limit 20")
    List<NearbyRow> findOpenNear(long categoryId, double latitude, double longitude);

    /** Open issues of every other category within a fixed distance, nearest first. */
    @Query(nativeQuery = true, value = NEARBY_COLUMNS + FROM_OPEN + " and i.category_id <> :categoryId"
            + " and ST_DWithin(i.location, " + POINT + ", :metres) order by distanceM, i.id limit 5")
    List<NearbyRow> findOpenNearInOtherCategories(long categoryId, double latitude, double longitude, double metres);

    /**
     * The same rule for one issue, and locks its row until the transaction ends, so the issue cannot be
     * closed or merged between this check and the report that joins it.
     */
    @Query(nativeQuery = true, value = "select i.id" + NEARBY_CONDITION + " and i.id = :issueId for update of i")
    Optional<Long> lockIfOpenNear(long issueId, long categoryId, double latitude, double longitude);

    /** Newest first. Merged issues are left out: the issue they were merged into stands for them. */
    @Query(nativeQuery = true, value = """
            select i.id, c.name as category, i.status, i.closure_reason as closureReason,
                   ST_Y(cast(i.location as geometry)) as latitude, ST_X(cast(i.location as geometry)) as longitude,
                   i.created_at as createdAt, i.resolution_round as resolutionRound
            from civic_issue i join category c on c.id = i.category_id
            where cast(i.location as geometry) && ST_MakeEnvelope(:west, :south, :east, :north, 4326)
              and i.status in (:statuses)
              and i.closure_reason is distinct from 'MERGED'
              and (:categoryId is null or i.category_id = :categoryId)
            order by i.created_at desc, i.id desc
            limit :limit
            """)
    List<MapRow> findInBox(double west, double south, double east, double north,
            Collection<String> statuses, Long categoryId, int limit);

    /**
     * The same issues, counted in a grid over the box. The middle is that of the issues, not of the cell,
     * so a number stands where the problems are.
     */
    @Query(nativeQuery = true, value = """
            select count(*) as count, avg(ST_Y(place)) as latitude, avg(ST_X(place)) as longitude
            from (
              select cast(i.location as geometry) as place from civic_issue i
              where cast(i.location as geometry) && ST_MakeEnvelope(:west, :south, :east, :north, 4326)
                and i.status in (:statuses)
                and i.closure_reason is distinct from 'MERGED'
                and (:categoryId is null or i.category_id = :categoryId)
            ) found
            group by width_bucket(ST_X(place), :west, :east, :columns), width_bucket(ST_Y(place), :south, :north, :rows)
            """)
    List<GroupRow> countInBox(double west, double south, double east, double north,
            Collection<String> statuses, Long categoryId, int columns, int rows);

    /** Every public issue, counted in squares of {@code size} degrees. */
    @Query(nativeQuery = true, value = """
            select category_id as categoryId, status, count(*) as count,
                   avg(ST_Y(place)) as latitude, avg(ST_X(place)) as longitude
            from (
              select category_id, status, cast(location as geometry) as place from civic_issue
              where status <> 'REJECTED' and closure_reason is distinct from 'MERGED'
            ) shown
            group by category_id, status, floor(ST_X(place) / :size), floor(ST_Y(place) / :size)
            """)
    List<CellRow> countInCells(double size);

    interface CellRow extends GroupRow {
        Long getCategoryId();
        IssueStatus getStatus();
    }

    interface GroupRow {
        Long getCount();
        Double getLatitude();
        Double getLongitude();
    }

    interface NearbyRow {
        Long getId();
        Long getCategoryId();
        String getCategory();
        IssueStatus getStatus();
        Double getDistanceM();
        Instant getCreatedAt();
    }

    interface MapRow {
        Long getId();
        String getCategory();
        IssueStatus getStatus();
        ClosureReason getClosureReason();
        Double getLatitude();
        Double getLongitude();
        Instant getCreatedAt();
        Integer getResolutionRound();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CivicIssue i where i.id = :id")
    Optional<CivicIssue> findForUpdate(long id);

    /** Open issues of any category around another issue, nearest first. */
    @Query(nativeQuery = true, value = """
            select i.id, i.category_id as categoryId, c.name as category, i.status, i.created_at as createdAt,
                   ST_Distance(i.location, here.location) as distanceM
            from civic_issue here
            join civic_issue i on i.id <> here.id and ST_DWithin(i.location, here.location, :metres)
            join category c on c.id = i.category_id
            where here.id = :issueId
              and i.status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')
              and (:departmentId is null or i.department_id = :departmentId)
            order by distanceM, i.id
            limit 20
            """)
    List<NearbyRow> findOpenAround(long issueId, Long departmentId, double metres);

    /** Skips rows that someone is voting on or another server is already closing. */
    @Query(nativeQuery = true, value = """
            select id from civic_issue where status = 'RESOLVED' and resolved_at <= :cutoff
            order by resolved_at limit :limit for update skip locked
            """)
    List<Long> lockResolvedBefore(Instant cutoff, int limit);

    /**
     * Open issues that have used up {@code level} times their allowed time, and nobody at that level was
     * told about this deadline yet. Skips rows that someone else holds.
     */
    @Query(nativeQuery = true, value = """
            select i.id, i.department_id as departmentId, i.reopen_count as reopenCount
            from civic_issue i join category c on c.id = i.category_id
            where i.status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')
              and i.due_at <= :now
              and i.due_at + make_interval(hours => c.sla_hours * (:level - 1)) <= :now
              and not exists (
                select 1 from escalation e
                where e.issue_id = i.id and e.round = i.reopen_count and e.level = :level and e.reason = 'OVERDUE')
            order by i.due_at, i.id
            limit :limit
            for update of i skip locked
            """)
    List<OverdueRow> lockOverdue(Instant now, int level, int limit);

    interface OverdueRow {
        Long getId();
        Long getDepartmentId();
        Integer getReopenCount();
    }

    @Query(nativeQuery = true, value = """
            select id from civic_issue
            where status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS') and id > :after
            order by id limit :limit for update skip locked
            """)
    List<Long> lockOpenAfter(long after, int limit);

    @Query(nativeQuery = true, value = "select ST_Distance(i.location, " + POINT + ")"
            + " from civic_issue i where i.id = :issueId")
    double distanceTo(long issueId, double latitude, double longitude);

    String FAILED_FIX = """
            select n.id as newIssueId, r.id as resolvedIssueId
            from civic_issue r
            join category c on c.id = r.category_id
            join civic_issue n on n.category_id = r.category_id and n.created_at > r.resolved_at
              and ST_DWithin(n.location, r.location, c.duplicate_radius_m)
            where r.status = 'RESOLVED'
              and n.status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')
              and\s""";

    /**
     * Two halves instead of "n.id in (…) or r.id in (…)": each half starts from the few given issues and
     * uses the spatial index for the other side. With the "or", PostgreSQL compared all pairs.
     */
    @Query(nativeQuery = true, value = FAILED_FIX + "n.id in (:ids) union " + FAILED_FIX
            + "r.id in (:ids) order by newIssueId, resolvedIssueId")
    List<FailedFixRow> findFailedFixHints(Collection<Long> ids);

    interface FailedFixRow {
        Long getNewIssueId();
        Long getResolvedIssueId();
    }

    @Query("select i from CivicIssue i join fetch i.category where i.id in :ids")
    List<CivicIssue> findWithCategory(Collection<Long> ids);
}
