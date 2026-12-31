package com.civicfix.analytics.domain;

import com.civicfix.analytics.data.AnalyticsQueries;
import com.civicfix.analytics.data.AnalyticsQueries.CountRow;
import com.civicfix.analytics.domain.Summary.Group;
import com.civicfix.identity.domain.Admin;
import com.civicfix.identity.domain.UserService;
import com.civicfix.workforce.domain.StaffService;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    /** With three closed issues, "67% verified" says nothing. Below this, the app says so. */
    static final int MINIMUM_SAMPLE = 10;

    private static final int WEEKS = 12;

    private final AnalyticsQueries queries;
    private final UserService users;
    private final StaffService staff;
    private final Clock clock;

    AnalyticsService(AnalyticsQueries queries, UserService users, StaffService staff, Clock clock) {
        this.queries = queries;
        this.users = users;
        this.staff = staff;
        this.clock = clock;
    }

    /** REPEATABLE_READ: all numbers describe the same moment, even if an issue closes in between. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(long adminId) {
        Admin admin = users.requireAdmin(adminId);
        List<CountRow> rows = queries.counts(admin.departmentId(), clock.instant());
        Map<Long, Counts> byCategory = sum(rows, CountRow::categoryId);
        Map<Long, Counts> byDepartment = sum(rows, CountRow::departmentId);
        Counts totals = rows.stream().map(CountRow::counts).reduce(Counts.NONE, Counts::plus);
        return new Summary(
                totals,
                totals.verifiedRate(MINIMUM_SAMPLE),
                totals.verified() < MINIMUM_SAMPLE ? null : queries.medianHoursToVerifiedRepair(admin.departmentId()),
                MINIMUM_SAMPLE,
                // A category of another department appears only if one of its issues belongs here.
                queries.categories().stream()
                        .filter(c -> admin.manages(c.departmentId()) || byCategory.containsKey(c.id()))
                        .map(c -> new Group(c.id(), c.name(), byCategory.getOrDefault(c.id(), Counts.NONE)))
                        .sorted(MOST_OPEN_FIRST).toList(),
                staff.departments(adminId).stream()
                        .filter(d -> admin.manages(d.getId()))
                        .map(d -> new Group(d.getId(), d.getName(), byDepartment.getOrDefault(d.getId(), Counts.NONE)))
                        .sorted(MOST_OPEN_FIRST).toList(),
                weeks(admin.departmentId()));
    }

    /** Includes weeks in which nothing happened, so that a chart does not hide them. */
    private List<Week> weeks(Long departmentId) {
        LocalDate thisWeek = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate first = thisWeek.minusWeeks(WEEKS - 1);
        Map<LocalDate, Week> found = queries.weeks(departmentId, first).stream()
                .collect(Collectors.toMap(Week::start, w -> w));
        return first.datesUntil(thisWeek.plusDays(1), Period.ofWeeks(1))
                .map(start -> found.getOrDefault(start, new Week(start, 0, 0, 0))).toList();
    }

    public PublicTotals publicTotals() {
        Counts all = queries.counts(null, clock.instant()).stream()
                .map(CountRow::counts).reduce(Counts.NONE, Counts::plus);
        return new PublicTotals(all.open(), all.awaiting(), all.verified(), all.unverified(),
                all.verifiedRate(MINIMUM_SAMPLE));
    }

    private static final Comparator<Group> MOST_OPEN_FIRST =
            Comparator.comparingLong((Group g) -> g.counts().open()).reversed().thenComparing(Group::name);

    private static Map<Long, Counts> sum(List<CountRow> rows, Function<CountRow, Long> key) {
        return rows.stream().collect(Collectors.toMap(key, CountRow::counts, Counts::plus));
    }
}
