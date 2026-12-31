package com.civicfix.analytics.data;

import com.civicfix.analytics.domain.Counts;
import com.civicfix.analytics.domain.Week;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Counting inside the database, so no issue has to be loaded. This module only reads, which is why it
 * may look at other modules' tables directly. A null department means all of them.
 */
@Repository
public class AnalyticsQueries {

    public record CountRow(long departmentId, long categoryId, Counts counts) {}

    public record CategoryRow(long id, String name, long departmentId) {}

    private final JdbcClient jdbc;

    AnalyticsQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<CountRow> counts(Long departmentId, Instant now) {
        return jdbc.sql("""
                select department_id, category_id,
                  count(*) filter (where status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')) as open,
                  count(*) filter (where status in ('REPORTED', 'UNDER_REVIEW', 'ASSIGNED', 'IN_PROGRESS')
                                     and due_at < :now) as overdue,
                  count(*) filter (where status = 'RESOLVED') as awaiting,
                  count(*) filter (where closure_reason = 'CITIZEN_VERIFIED') as verified,
                  count(*) filter (where closure_reason = 'UNVERIFIED') as unverified,
                  count(*) filter (where status = 'REJECTED') as rejected
                from civic_issue
                where cast(:department as bigint) is null or department_id = :department
                group by department_id, category_id
                """)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("department", departmentId)
                .query((row, n) -> new CountRow(row.getLong("department_id"), row.getLong("category_id"),
                        new Counts(row.getLong("open"), row.getLong("overdue"), row.getLong("awaiting"),
                                row.getLong("verified"), row.getLong("unverified"), row.getLong("rejected"))))
                .list();
    }

    /** The median, because one repair that took a year would pull an average far up. Null without any. */
    public Double medianHoursToVerifiedRepair(Long departmentId) {
        return jdbc.sql("""
                select percentile_cont(0.5) within group (order by extract(epoch from resolved_at - created_at)) / 3600
                from civic_issue
                where closure_reason = 'CITIZEN_VERIFIED'
                  and (cast(:department as bigint) is null or department_id = :department)
                """)
                .param("department", departmentId)
                .query((row, n) -> row.getObject(1, Double.class)).list().getFirst();
    }

    /** What came in and what was closed, by week. Weeks without either are left out. */
    public List<Week> weeks(Long departmentId, LocalDate from) {
        return jdbc.sql("""
                select week, sum(reported) as reported, sum(verified) as verified, sum(unverified) as unverified
                from (
                  select cast(date_trunc('week', created_at at time zone 'UTC') as date) as week,
                         1 as reported, 0 as verified, 0 as unverified
                  from civic_issue
                  where created_at >= :from and closure_reason is distinct from 'MERGED'
                    and (cast(:department as bigint) is null or department_id = :department)
                  union all
                  select cast(date_trunc('week', closed_at at time zone 'UTC') as date), 0,
                         case when closure_reason = 'CITIZEN_VERIFIED' then 1 else 0 end,
                         case when closure_reason = 'UNVERIFIED' then 1 else 0 end
                  from civic_issue
                  where closed_at >= :from and closure_reason <> 'MERGED'
                    and (cast(:department as bigint) is null or department_id = :department)
                ) events
                group by week order by week
                """)
                .param("from", from.atStartOfDay().atOffset(ZoneOffset.UTC)).param("department", departmentId)
                .query((row, n) -> new Week(row.getObject("week", LocalDate.class), row.getLong("reported"),
                        row.getLong("verified"), row.getLong("unverified")))
                .list();
    }

    public List<CategoryRow> categories() {
        return jdbc.sql("select id, name, department_id from category")
                .query((row, n) -> new CategoryRow(row.getLong(1), row.getString(2), row.getLong(3))).list();
    }
}
