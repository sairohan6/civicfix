package com.civicfix.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.IssueJourney;
import com.civicfix.MutableClock;
import com.civicfix.ReportTestClient;
import com.civicfix.verification.domain.VerificationService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class NotificationTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;

    @Autowired
    ReportTestClient client;

    @Autowired
    IssueJourney journey;

    @Autowired
    VerificationService verifications;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private long pothole;
    private long admin;
    private long worker;
    private long asha;
    private long ravi;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        admin = client.staff("DEPT_ADMIN", client.departmentOf(pothole));
        worker = client.staff("WORKER", client.departmentOf(pothole));
        asha = client.citizen();
        ravi = client.citizen();
    }

    @AfterEach
    void realTime() {
        clock.reset();
    }

    @Test
    void everyoneHearsWhatConcernsThemAndNothingAboutTheirOwnActions() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        client.join(ravi, pothole, LAT, LNG, issue);
        journey.repair(admin, worker, issue);
        journey.dispute(ravi, issue);
        journey.repair(admin, worker, issue);
        journey.confirm(asha, issue);
        journey.confirm(ravi, issue);

        String name = "Pothole or damaged road #" + issue;
        assertThat(messages(asha)).containsExactly(
                name + " is being reviewed.",
                "Work on " + name + " has started.",
                name + " was marked as repaired. Please check if it is fixed.",
                name + " is open again, because someone says it is not fixed.",
                "Work on " + name + " has started.",
                name + " was marked as repaired. Please check if it is fixed.",
                name + " is closed. The people who reported it confirmed the repair.");
        assertThat(messages(ravi)).hasSize(5).noneMatch(m -> m.contains("open again") || m.contains("is closed"));
        assertThat(messages(worker)).containsExactly("New task: " + name + ".", "New task: " + name + ".");
        assertThat(messages(admin)).containsExactly(
                "New report: " + name + ".",
                "A reporter says the repair of " + name + " did not work. It is open again.");
    }

    @Test
    void aMergeTellsTheMovedReportersAndTheWorkerWhoLosesTheTask() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long target = client.report(ravi, pothole, LAT + 1, LNG).issueId();
        journey.review(admin, issue, 2);
        journey.assign(admin, issue, worker);

        journey.merge(admin, issue, target);

        assertThat(messages(asha)).last().asString().contains("same problem as issue #" + target);
        assertThat(messages(ravi)).isEmpty();
        assertThat(messages(worker)).last().asString().contains("no longer your task");
    }

    @Test
    void aReassignmentTellsBothWorkers() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long colleague = client.staff("WORKER", client.departmentOf(pothole));
        journey.review(admin, issue, 2);
        journey.assign(admin, issue, worker);
        journey.assign(admin, issue, colleague);
        assertThat(messages(worker)).hasSize(2).last().asString().contains("no longer your task");
        assertThat(messages(colleague)).hasSize(1);
    }

    @Test
    void aRefusedActionTellsNobody() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long stranger = client.staff("WORKER", client.departmentOf(client.category("Water leak")));
        journey.review(admin, issue, 2);
        assertThat(journey.assign(admin, issue, stranger).status()).isEqualTo(400);
        assertThat(messages(stranger)).isEmpty();
        assertThat(messages(asha)).hasSize(1);
    }

    @Test
    void anUnansweredRepairTellsItsReporters() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        journey.repair(admin, worker, issue);
        clock.advance(Duration.ofDays(8));
        verifications.closeUnanswered();
        assertThat(messages(asha)).last().asString().contains("not enough people confirmed");
    }

    @Test
    void theUnreadCountGoesDownAsMessagesAreRead() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        journey.repair(admin, worker, issue);
        assertThat(unread(asha)).isEqualTo(3);

        var list = client.get(asha, "/api/v1/notifications?size=2");
        assertThat(list.<Integer>read("$.totalItems")).isEqualTo(3);
        assertThat(list.<String>read("$.items[0].message")).contains("marked as repaired"); // newest first
        assertThat(list.<String>read("$.items[0].type")).isEqualTo("REPORT_UPDATE");
        assertThat(list.<Boolean>read("$.items[0].read")).isFalse();
        int first = list.read("$.items[0].id");

        assertThat(read(asha, first)).isEqualTo(204);
        assertThat(read(asha, first)).isEqualTo(204);
        assertThat(unread(asha)).isEqualTo(2);

        assertThat(client.post(asha, "/api/v1/notifications/read-all", "").status()).isEqualTo(204);
        assertThat(unread(asha)).isZero();
        assertThat(unread(admin)).isEqualTo(1);
    }

    @Test
    void notificationsArePrivate() {
        client.report(asha, pothole, LAT, LNG);
        int adminsOwn = client.get(admin, "/api/v1/notifications").read("$.items[0].id");
        assertThat(client.get(asha, "/api/v1/notifications").<List<Object>>read("$.items")).isEmpty();
        assertThat(read(asha, adminsOwn)).isEqualTo(404);
        assertThat(unread(admin)).isEqualTo(1);
        assertThat(client.get(null, "/api/v1/notifications").status()).isEqualTo(401);
        assertThat(client.get(null, "/api/v1/notifications/unread-count").status()).isEqualTo(401);
    }

    private List<String> messages(long person) {
        return jdbc.sql("select message from notification where user_id = ? order by id").param(person)
                .query(String.class).list();
    }

    private int unread(long person) {
        return client.get(person, "/api/v1/notifications/unread-count").read("$.unread");
    }

    private int read(long person, long notification) {
        return client.post(person, "/api/v1/notifications/" + notification + "/read", "").status();
    }
}
