package com.civicfix.issue;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.IssueJourney;
import com.civicfix.MutableClock;
import com.civicfix.ReportTestClient;
import com.civicfix.issue.domain.EscalationService;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The scheduled run is switched off in tests, so each test decides when the job runs. */
@IntegrationTest
class EscalationTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;

    @Autowired
    ReportTestClient client;

    @Autowired
    IssueJourney journey;

    @Autowired
    EscalationService escalations;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private long pothole; // 72 hours
    private long roads;
    private long admin;
    private long superAdmin;
    private long worker;

    @BeforeEach
    void setUp() {
        client.clearMap();
        clock.reset();
        pothole = client.category("Pothole");
        roads = client.departmentOf(pothole);
        admin = client.staff("DEPT_ADMIN", roads);
        superAdmin = client.staff("SUPER_ADMIN", null);
        worker = client.staff("WORKER", roads);
    }

    @AfterEach
    void realTime() {
        clock.reset();
    }

    @Test
    void anOverdueIssueGoesToTheDepartmentAdminAndLaterToTheSuperAdmin() {
        long otherAdmin = client.staff("DEPT_ADMIN", client.departmentOf(client.category("Water leak")));
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();

        clock.advance(Duration.ofHours(71));
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isZero();

        clock.advance(Duration.ofHours(2));
        escalations.escalateOverdue();
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isEqualTo(1);
        assertThat(alerts(superAdmin, issue, "")).isZero();
        assertThat(client.get(admin, "/api/v1/issues").<Integer>read("$.items[0].escalationLevel")).isEqualTo(1);

        clock.advance(Duration.ofHours(70)); // 143 of 144
        escalations.escalateOverdue();
        assertThat(alerts(superAdmin, issue, "")).isZero();

        clock.advance(Duration.ofHours(2));
        escalations.escalateOverdue();
        escalations.escalateOverdue();
        assertThat(alerts(superAdmin, issue, "twice")).isEqualTo(1);
        assertThat(alerts(admin, issue, "overdue")).isEqualTo(1);
        assertThat(alerts(otherAdmin, issue, "")).isZero();
        assertThat(alerts(asha, issue, "")).isZero();
        assertThat(client.get(admin, "/api/v1/issues/" + issue).<List<Integer>>read("$.escalations[*].level"))
                .containsExactly(1, 2);
    }

    @Test
    void aDepartmentWithoutAnAdminIsWatchedByTheSuperAdmin() {
        jdbc.sql("update app_user set enabled = false where role = 'DEPT_ADMIN' and department_id = ?")
                .param(roads).update();
        long issue = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        clock.advance(Duration.ofHours(73));
        escalations.escalateOverdue();
        assertThat(alerts(superAdmin, issue, "overdue")).isEqualTo(1);
    }

    @Test
    void onlyOpenWorkIsEscalatedAndAReopenedIssueHasANewDeadline() {
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        journey.repair(admin, worker, issue);
        clock.advance(Duration.ofDays(6)); // waiting for the reporters is not the team's delay
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isZero();

        journey.dispute(asha, issue);
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isZero();
        clock.advance(Duration.ofHours(73));
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isEqualTo(1);

        // Repaired and disputed again: the next deadline can be missed too, and that is told again.
        journey.repair(admin, worker, issue);
        journey.dispute(asha, issue);
        assertThat(client.get(admin, "/api/v1/issues").<Integer>read("$.items[0].escalationLevel"))
                .isEqualTo(2); // the repeated failure, not the old deadline
        clock.advance(Duration.ofHours(73));
        escalations.escalateOverdue();
        assertThat(alerts(admin, issue, "overdue")).isEqualTo(2);
    }

    @Test
    void theSuperAdminHearsOfEveryReopeningFromTheSecondOn() {
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        for (int reopening = 1; reopening <= 3; reopening++) {
            journey.repair(admin, worker, issue);
            assertThat(journey.dispute(asha, issue).status()).isEqualTo(204);
            assertThat(alerts(superAdmin, issue, "keep failing")).isEqualTo(reopening - 1);
        }
    }

    @RepeatedTest(5)
    void twoJobsAtOnceNeverTellAnyoneTwice() throws Exception {
        List<Long> overdue = IntStream.range(0, 8).mapToObj(i ->
                client.report(client.citizen(), pothole, LAT + i, LNG).issueId()).toList();
        clock.advance(Duration.ofDays(7)); // both levels are due
        Callable<Integer> job = () -> {
            escalations.escalateOverdue();
            return 0;
        };

        IssueJourney.together(job, job, job);

        for (long issue : overdue) {
            assertThat(alerts(admin, issue, "overdue")).isEqualTo(1);
            assertThat(alerts(superAdmin, issue, "twice")).isEqualTo(1);
            assertThat(jdbc.sql("select count(*) from escalation where issue_id = ?").param(issue)
                    .query(Long.class).single()).isEqualTo(2);
        }
    }

    private long alerts(long person, long issue, String text) {
        return jdbc.sql("""
                select count(*) from notification
                where user_id = ? and issue_id = ? and message not like 'New report%'
                  and message not like '%did not work%' and message like '%' || ? || '%'
                """).params(person, issue, text).query(Long.class).single();
    }
}
