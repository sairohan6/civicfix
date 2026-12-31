package com.civicfix.issue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.civicfix.IntegrationTest;
import com.civicfix.IssueJourney;
import com.civicfix.MutableClock;
import com.civicfix.ReportTestClient;
import com.civicfix.issue.domain.PriorityService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class PriorityTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;

    @Autowired
    ReportTestClient client;

    @Autowired
    IssueJourney journey;

    @Autowired
    PriorityService priorities;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private long pothole;
    private long admin;
    private long worker;

    @BeforeEach
    void setUp() {
        client.clearMap();
        clock.reset();
        pothole = client.category("Pothole"); // safety 0.8, 72 hours
        admin = client.staff("DEPT_ADMIN", client.departmentOf(pothole));
        worker = client.staff("WORKER", client.departmentOf(pothole));
    }

    @AfterEach
    void realTime() {
        clock.reset();
    }

    @Test
    void everyChangeUpdatesTheScoreAtOnce() {
        long issue = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        assertThat(score(issue)).isCloseTo(11.67 + 20, within(0.05)); // severity 2 until someone reviews it

        client.join(client.citizen(), pothole, LAT, LNG, issue);
        assertThat(score(issue)).isCloseTo(11.67 + 20 + 4.63, within(0.05));

        journey.review(admin, issue, 4);
        assertThat(score(issue)).isCloseTo(35 + 20 + 4.63, within(0.05));

        journey.review(admin, issue, 1); // the status stays the same
        assertThat(score(issue)).isCloseTo(20 + 4.63, within(0.05));
    }

    @Test
    void aMergeCountsTheReportersOfBoth() {
        long issue = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        long target = client.report(client.citizen(), pothole, LAT + 1, LNG).issueId();
        double before = score(target);
        assertThat(journey.merge(admin, issue, target).status()).isEqualTo(204);
        assertThat(score(target)).isCloseTo(before + 4.63, within(0.05));
        assertThat(score(issue)).isZero();
    }

    @Test
    void theAdminSeesWhyAndTheQueueStartsWithTheHighest() {
        long low = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        long high = client.report(client.citizen(), pothole, LAT + 1, LNG).issueId();
        journey.review(admin, low, 1);
        journey.review(admin, high, 4);

        var queue = client.get(admin, "/api/v1/issues");
        assertThat(queue.<List<Integer>>read("$.items[*].issue.id")).startsWith((int) high, (int) low);
        var details = client.get(admin, "/api/v1/issues/" + high);
        assertThat(details.<List<String>>read("$.issue.priority.parts[*].signal"))
                .containsExactly("SEVERITY", "SAFETY", "REPORTERS", "AGE");
        assertThat(details.<List<Integer>>read("$.issue.priority.parts[*].max")).containsExactly(35, 25, 20, 20);
        assertThat(details.<Double>read("$.issue.priority.parts[0].points")).isEqualTo(35.0);
        assertThat(details.<Double>read("$.issue.priority.score")).isEqualTo(score(high));
    }

    @Test
    void waitingRaisesTheScoreWithoutMakingOpenScreensOutdated() {
        long issue = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        double before = score(issue);
        long version = journey.version(issue);

        clock.advance(Duration.ofHours(36));
        assertThat(score(issue)).isEqualTo(before);
        priorities.recalculateOpen();

        assertThat(score(issue)).isCloseTo(before + 10, within(0.05));
        assertThat(journey.version(issue)).isEqualTo(version);
    }

    @Test
    void finishedWorkHasNoPriorityAndAReopenedIssueStartsWaitingAgain() {
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        clock.advance(Duration.ofHours(72));
        journey.repair(admin, worker, issue);
        assertThat(score(issue)).isZero();
        assertThat(client.get(admin, "/api/v1/issues/" + issue).<Object>read("$.issue.priority")).isNull();
        priorities.recalculateOpen();
        assertThat(score(issue)).isZero();

        journey.dispute(asha, issue);
        assertThat(score(issue)).isCloseTo(11.67 + 20, within(0.05));
    }

    @RepeatedTest(5)
    void twoPeopleWhoJoinAtOnceBothCount() throws Exception {
        long issue = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        long asha = client.citizen();
        long ravi = client.citizen();
        assertThat(IssueJourney.together(
                () -> client.join(asha, pothole, LAT, LNG, issue).status(),
                () -> client.join(ravi, pothole, LAT, LNG, issue).status())).containsExactly(201, 201);
        assertThat(score(issue)).isCloseTo(11.67 + 20 + 7.33, within(0.05)); // three reporters
    }

    private double score(long issue) {
        return jdbc.sql("select priority_score from civic_issue where id = ?").param(issue)
                .query(Double.class).single();
    }
}
