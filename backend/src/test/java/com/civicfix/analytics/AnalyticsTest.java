package com.civicfix.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class AnalyticsTest {

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    private long pothole;
    private long leak; // another department
    private long roads;
    private long admin;
    private long superAdmin;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        leak = client.category("Water leak");
        roads = client.departmentOf(pothole);
        admin = client.staff("DEPT_ADMIN", roads);
        superAdmin = client.staff("SUPER_ADMIN", null);
    }

    @Test
    void everyIssueIsCountedOnceUnderItsRealOutcome() {
        int before = summary(admin).read("$.totals.rejected"); // clearMap leaves rejected issues behind.
        issue(pothole, "REPORTED", null, 10, 1);
        issue(pothole, "IN_PROGRESS", null, -1, 1);
        issue(pothole, "RESOLVED", null, -1, 1); // past its deadline, but no longer the team's turn
        issue(pothole, "CLOSED", "CITIZEN_VERIFIED", -1, 1);
        issue(pothole, "CLOSED", "UNVERIFIED", -1, 1);
        issue(pothole, "CLOSED", "UNVERIFIED", -1, 1);
        issue(pothole, "REJECTED", null, -1, 1);

        var totals = summary(admin);
        assertThat(totals.<Integer>read("$.totals.open")).isEqualTo(2);
        assertThat(totals.<Integer>read("$.totals.overdue")).isEqualTo(1);
        assertThat(totals.<Integer>read("$.totals.awaiting")).isEqualTo(1);
        assertThat(totals.<Integer>read("$.totals.verified")).isEqualTo(1);
        assertThat(totals.<Integer>read("$.totals.unverified")).isEqualTo(2);
        assertThat(totals.<Integer>read("$.totals.rejected")).isEqualTo(before + 1);
    }

    @Test
    void theRateNeedsTenClosedIssuesAndCountsUnverifiedAgainstIt() {
        close(pothole, "CITIZEN_VERIFIED", 6, 24);
        close(pothole, "UNVERIFIED", 3, 24);
        assertThat(summary(admin).<Object>read("$.verifiedRate")).isNull();
        assertThat(summary(admin).<Integer>read("$.minimumSample")).isEqualTo(10);

        close(pothole, "UNVERIFIED", 1, 24);
        assertThat(summary(admin).<Double>read("$.verifiedRate")).isEqualTo(0.6);

        long target = issue(pothole, "REPORTED", null, 1, 1);
        jdbc.sql("""
                insert into civic_issue (category_id, department_id, location, status, closure_reason, merged_into_id, due_at)
                select category_id, department_id, location, 'CLOSED', 'MERGED', id, due_at from civic_issue where id = ?
                """).param(target).update();
        assertThat(summary(admin).<Double>read("$.verifiedRate")).isEqualTo(0.6);
    }

    @Test
    void theMedianIsNotPulledUpByOneSlowRepairAndIgnoresUnverifiedOnes() {
        close(pothole, "CITIZEN_VERIFIED", 9, 48);
        close(pothole, "UNVERIFIED", 20, 1);
        assertThat(summary(admin).<Object>read("$.medianHours")).isNull(); // nine verified are too few

        close(pothole, "CITIZEN_VERIFIED", 1, 24 * 365);
        assertThat(summary(admin).<Double>read("$.medianHours")).isCloseTo(48, within(0.01));
    }

    @Test
    void aDepartmentAdminSeesOnlyTheirDepartment() {
        issue(pothole, "REPORTED", null, 1, 1);
        issue(leak, "REPORTED", null, 1, 1);
        issue(leak, "REPORTED", null, 1, 1);
        close(leak, "CITIZEN_VERIFIED", 12, 5);

        var own = summary(admin);
        assertThat(own.<Integer>read("$.totals.open")).isEqualTo(1);
        assertThat(own.<Integer>read("$.totals.verified")).isZero();
        assertThat(own.<Object>read("$.medianHours")).isNull();
        assertThat(own.<List<Integer>>read("$.departments[*].id")).containsExactly((int) roads);
        assertThat(own.<List<String>>read("$.categories[*].name"))
                .containsExactly("Pothole or damaged road", "Fallen tree or branch");

        var all = summary(superAdmin);
        assertThat(all.<Integer>read("$.totals.open")).isEqualTo(3);
        assertThat(all.<List<String>>read("$.categories[*].name")).hasSize(7).startsWith("Water leak");
        assertThat(all.<List<Object>>read("$.departments")).hasSize(4);
        assertThat(all.<Integer>read("$.departments[0].counts.open")).isEqualTo(2);
    }

    @Test
    void theLastTwelveWeeksShowWhatCameInAndWhatWasClosed() {
        int before = summary(admin).read("$.weeks[11].reported"); // clearMap leaves rejected issues behind.
        long old = issue(pothole, "CLOSED", "UNVERIFIED", 1, 1);
        long now = issue(pothole, "CLOSED", "CITIZEN_VERIFIED", 1, 1);
        issue(leak, "REPORTED", null, 1, 1);
        jdbc.sql("update civic_issue set created_at = now(), closed_at = now() where id = ?").param(now).update();
        jdbc.sql("update civic_issue set closed_at = now() - interval '7 days' where id = ?").param(old).update();

        var summary = summary(admin);
        assertThat(summary.<List<Object>>read("$.weeks")).hasSize(12);
        assertThat(summary.<Integer>read("$.weeks[11].reported")).isEqualTo(before + 1);
        assertThat(summary.<Integer>read("$.weeks[11].verified")).isEqualTo(1);
        assertThat(summary.<Integer>read("$.weeks[11].unverified")).isZero();
        assertThat(summary.<Integer>read("$.weeks[10].unverified")).isEqualTo(1);
    }

    @Test
    void theStartPageGetsOnlyTotals() {
        close(leak, "CITIZEN_VERIFIED", 9, 5);
        close(pothole, "UNVERIFIED", 1, 5);
        var totals = client.get(null, "/api/v1/public/totals");
        assertThat(totals.<java.util.Map<String, Object>>read("$"))
                .containsOnlyKeys("open", "awaiting", "verified", "unverified", "verifiedRate")
                .containsEntry("verified", 9).containsEntry("verifiedRate", 0.9);
    }

    @Test
    void withoutAnyIssuesItIsEmptyAndNotAnError() {
        var empty = summary(superAdmin);
        assertThat(empty.<Integer>read("$.totals.open")).isZero();
        assertThat(empty.<Object>read("$.verifiedRate")).isNull();
        assertThat(empty.<Object>read("$.medianHours")).isNull();
    }

    @Test
    void onlyAdminsMaySeeIt() {
        assertThat(summary(client.citizen()).status()).isEqualTo(403);
        assertThat(summary(client.staff("WORKER", roads)).status()).isEqualTo(403);
        assertThat(client.get(null, "/api/v1/analytics/summary").status()).isEqualTo(401);
    }

    private Result summary(long person) {
        return client.get(person, "/api/v1/analytics/summary");
    }

    private void close(long category, String reason, int count, int hoursToRepair) {
        for (int i = 0; i < count; i++) {
            issue(category, "CLOSED", reason, -1, hoursToRepair);
        }
    }

    private long issue(long category, String status, String reason, int dueInHours, int hoursToRepair) {
        return jdbc.sql("""
                insert into civic_issue (category_id, department_id, location, status, closure_reason,
                                         due_at, created_at, resolved_at)
                select id, department_id, ST_SetSRID(ST_MakePoint(78.5, 17.4), 4326)::geography, ?, ?,
                       now() + make_interval(hours => ?), now() - interval '400 days',
                       now() - interval '400 days' + make_interval(hours => ?)
                from category where id = ? returning id
                """).params(Arrays.asList(status, reason, dueInHours, hoursToRepair, category))
                .query(Long.class).single();
    }
}
