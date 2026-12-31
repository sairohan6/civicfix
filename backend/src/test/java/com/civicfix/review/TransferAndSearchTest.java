package com.civicfix.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.IssueJourney;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class TransferAndSearchTest {

    @Autowired
    ReportTestClient client;

    @Autowired
    IssueJourney journey;

    @Autowired
    JdbcClient jdbc;

    private long pothole;
    private long roads;
    private long water;
    private long asha;
    private long admin;
    private long waterAdmin;
    private long worker;
    private long issue;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        roads = client.departmentOf(pothole);
        water = client.departmentOf(client.category("Water leak"));
        asha = client.citizen();
        admin = client.staff("DEPT_ADMIN", roads);
        waterAdmin = client.staff("DEPT_ADMIN", water);
        worker = client.staff("WORKER", roads);
        issue = client.report(asha, pothole, 17.4, 78.5).issueId();
    }

    @Test
    void theIssueChangesHandsWithAReasonAndTheWorkerLosesTheTask() {
        journey.review(admin, issue, 2);
        journey.assign(admin, issue, worker);
        journey.start(worker, issue);

        assertThat(transfer(admin, water, "A burst pipe causes the hole").status()).isEqualTo(204);

        assertThat(client.get(admin, "/api/v1/issues/" + issue).status()).isEqualTo(403);
        Result now = client.get(waterAdmin, "/api/v1/issues/" + issue);
        assertThat(now.<String>read("$.issue.status")).isEqualTo("UNDER_REVIEW");
        assertThat(now.<Object>read("$.worker")).isNull();
        assertThat(client.get(asha, "/api/v1/issues/" + issue + "/timeline").<String>read("$[-1].note"))
                .isEqualTo("Moved to Water and Drainage: A burst pipe causes the hole");
        assertThat(client.get(worker, "/api/v1/worker/tasks").<List<Object>>read("$")).isEmpty();
        assertThat(messages(waterAdmin)).anyMatch(m -> m.contains("was moved to your department"));
        assertThat(messages(worker)).anyMatch(m -> m.contains("no longer your task"));
    }

    @Test
    void aSuperAdminMayTransferAndNobodyElseMay() {
        for (long person : new long[] {asha, worker, waterAdmin}) {
            assertThat(transfer(person, water, "Not theirs to move").status()).isEqualTo(403);
        }
        assertThat(transfer(client.staff("SUPER_ADMIN", null), water, "Wrong department").status()).isEqualTo(204);
    }

    @Test
    void mistakesAndOutdatedScreensAreRefused() {
        assertThat(transfer(admin, water, "no").<String>read("$.errors.reason")).isNotBlank();
        assertThat(transfer(admin, roads, "Same department").<String>read("$.errors.departmentId")).contains("already");
        assertThat(transfer(admin, 999_999, "Unknown one").status()).isEqualTo(400);
        assertThat(client.post(admin, "/api/v1/issues/" + issue + "/transfer",
                "{\"version\":99,\"departmentId\":" + water + ",\"reason\":\"Old screen\"}").status()).isEqualTo(409);
        client.setStatus(issue, "RESOLVED", null, null);
        assertThat(transfer(admin, water, "Too late now").status()).isEqualTo(409);
    }

    @Test
    void theQueueCanBeSearchedAndFiltered() {
        long other = client.report(asha, pothole, 17.5, 78.5).issueId();
        jdbc.sql("update report set description = 'Deep hole near Charminar bus stop' where issue_id = ?").param(other).update();
        jdbc.sql("update civic_issue set due_at = now() - interval '1 hour', severity = 4 where id = ?").param(other).update();

        assertThat(ids(admin, "")).containsExactlyInAnyOrder((int) issue, (int) other);
        assertThat(ids(admin, "&q=#" + issue)).containsExactly((int) issue);
        assertThat(ids(admin, "&q=CHARMINAR bus")).containsExactly((int) other);
        assertThat(ids(admin, "&q=charm")).containsExactly((int) other); // The last word may be unfinished.
        assertThat(ids(admin, "&q=nowhere")).isEmpty();
        assertThat(ids(admin, "&q=' ) | !")).isEmpty(); // Search signs are text, not commands.
        assertThat(ids(admin, "&overdue=true")).containsExactly((int) other);
        assertThat(ids(admin, "&severity=4")).containsExactly((int) other);
        assertThat(ids(admin, "&categoryId=" + client.category("Fallen"))).isEmpty();
        // Knowing a number or a word does not open another department.
        assertThat(ids(waterAdmin, "&q=" + issue)).isEmpty();
        assertThat(ids(waterAdmin, "&q=charminar")).isEmpty();
        assertThat(client.get(asha, "/api/v1/issues?q=charminar").status()).isEqualTo(403);
    }

    @Test
    void theQueueStopsCountingAtTenThousand() {
        jdbc.sql("""
                insert into civic_issue (category_id, department_id, location, due_at)
                select c.id, c.department_id, ST_SetSRID(ST_MakePoint(78.5, 17.4), 4326)::geography, now()
                from category c, generate_series(1, ?) where c.id = ?
                """).params(10_500, pothole).update();

        Result queue = client.get(admin, "/api/v1/issues?status=REPORTED&page=400");
        assertThat(queue.<Integer>read("$.totalItems")).isEqualTo(10_001); // means: more than 10,000
        assertThat(queue.<List<Object>>read("$.items")).hasSize(20);
        assertThat(client.get(admin, "/api/v1/issues?status=ASSIGNED").<Integer>read("$.totalItems")).isZero();
        client.clearMap();
    }

    private List<Integer> ids(long person, String more) {
        return client.get(person, "/api/v1/issues?status=REPORTED" + more).read("$.items[*].issue.id");
    }

    private List<String> messages(long person) {
        return client.get(person, "/api/v1/notifications").read("$.items[*].message");
    }

    private Result transfer(long person, long department, String reason) {
        return client.post(person, "/api/v1/issues/" + issue + "/transfer", "{\"version\":" + journey.version(issue)
                + ",\"departmentId\":" + department + ",\"reason\":\"" + reason + "\"}");
    }
}
