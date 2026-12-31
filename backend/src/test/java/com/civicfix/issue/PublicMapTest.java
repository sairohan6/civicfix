package com.civicfix.issue;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class PublicMapTest {

    private static final String BOX = "/api/v1/public/issues?bbox=78.4,17.3,78.6,17.5";

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    private long pothole;
    private long garbage;
    private long asha;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        garbage = client.category("Uncollected");
        asha = client.citizen();
    }

    @Test
    void anyoneSeesIssuesWithoutPrivateDetails() {
        client.report(asha, pothole, 17.4123456, 78.5123456);

        var response = client.get(null, BOX);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.<Map<String, Object>>read("$.items[0]"))
                .containsOnlyKeys("id", "category", "status", "closureReason", "latitude", "longitude", "reportedAt", "photos")
                .containsEntry("latitude", 17.4123).containsEntry("longitude", 78.5123);
        assertThat(response.body()).doesNotContain("Private Name", "needs fixing", "17.41234");
    }

    @Test
    void onlyIssuesInsideTheBoxAndCategoryAreReturned() {
        long hole = client.report(asha, pothole, 17.41, 78.51).issueId();
        long bin = client.report(asha, garbage, 17.42, 78.51).issueId();
        client.report(asha, pothole, 17.6, 78.51); // north of the box

        assertThat(ids(BOX)).containsExactly(bin, hole);
        assertThat(ids(BOX + "&category=" + pothole)).containsExactly(hole);
        assertThat(ids("/api/v1/public/issues?bbox=-180,-90,180,90")).hasSize(3);
    }

    @Test
    void rejectedAndMergedIssuesStayHidden() {
        long shown = client.report(asha, pothole, 17.41, 78.51).issueId();
        long rejected = client.report(asha, pothole, 17.42, 78.51).issueId();
        long merged = client.report(asha, pothole, 17.43, 78.51).issueId();
        long verified = client.report(asha, pothole, 17.44, 78.51).issueId();
        client.setStatus(rejected, "REJECTED", null, null);
        client.setStatus(merged, "CLOSED", "MERGED", shown);
        client.setStatus(verified, "CLOSED", "CITIZEN_VERIFIED", null);

        assertThat(ids(BOX)).containsExactly(verified, shown);
        assertThat(ids(BOX + "&status=REPORTED,ASSIGNED")).containsExactly(shown);
        assertThat(ids(BOX + "&status=CLOSED")).containsExactly(verified);
        assertThat(client.get(null, BOX + "&status=REJECTED").status()).isEqualTo(400);
    }

    @Test
    void aCrowdedMapCountsEveryIssueInsteadOfHidingSome() {
        crowd(500, 78.45);
        var full = client.get(null, BOX);
        assertThat(full.<List<Object>>read("$.items")).hasSize(500);
        assertThat(full.<List<Object>>read("$.groups")).isEmpty();

        crowd(1, 78.5512345); // alone in its part of the map
        var crowded = client.get(null, BOX);
        assertThat(crowded.<Integer>read("$.total")).isEqualTo(501);
        assertThat(crowded.<List<Object>>read("$.items")).hasSize(20);
        assertThat(crowded.<List<Integer>>read("$.groups[*].count")).containsExactlyInAnyOrder(500, 1);
        // Even a group of one does not give away the exact place.
        assertThat(crowded.<List<Double>>read("$.groups[?(@.count == 1)].longitude")).containsExactly(78.5512);

        assertThat(client.get(null, BOX + "&category=" + garbage).<Integer>read("$.total")).isZero();
    }

    @Test
    void onePublicIssueShowsItsStepsWithoutNotesOrExactPlace() {
        long issue = client.report(asha, pothole, 17.4123456, 78.5123456).issueId();
        jdbc.sql("insert into status_history (issue_id, from_status, to_status, note) values (?, 'REPORTED', 'UNDER_REVIEW', 'Call Mr Rao')")
                .param(issue).update();
        String path = "/api/v1/public/issues/" + issue;

        var shown = client.get(null, path);
        assertThat(shown.<List<String>>read("$.steps[*].status")).containsExactly("REPORTED", "UNDER_REVIEW");
        assertThat(shown.<Double>read("$.issue.latitude")).isEqualTo(17.4123);
        assertThat(shown.body()).doesNotContain("Mr Rao", "Private Name", "needs fixing", "17.41234");

        client.setStatus(issue, "REJECTED", null, null);
        assertThat(client.get(null, path).status()).isEqualTo(404);
        client.setStatus(issue, "CLOSED", "MERGED", client.report(asha, pothole, 17.45, 78.51).issueId());
        assertThat(client.get(null, path).status()).isEqualTo(404);
        assertThat(client.get(null, "/api/v1/public/issues/999999999").status()).isEqualTo(404);

        // Its reporter still finds it, and nobody else does.
        assertThat(client.get(asha, "/api/v1/reports/mine/" + issue).<List<Object>>read("$")).hasSize(1);
        assertThat(client.get(client.citizen(), "/api/v1/reports/mine/" + issue).status()).isEqualTo(404);
    }

    @Test
    void aCrowdedStreetIsCountedExactly() {
        crowd(501, 78.45);
        crowd(3, 78.4521); // about 200 m further on

        assertThat(client.get(null, "/api/v1/public/issues?bbox=78.449,17.409,78.452,17.411").<Integer>read("$.total")).isEqualTo(501);
        assertThat(client.get(null, "/api/v1/public/issues?bbox=78.449,17.409,78.453,17.411").<Integer>read("$.total")).isEqualTo(504);
    }

    private void crowd(int count, double longitude) {
        jdbc.sql("""
                insert into civic_issue (category_id, department_id, location, due_at)
                select c.id, c.department_id, ST_SetSRID(ST_MakePoint(?, 17.41), 4326)::geography, now()
                from category c, generate_series(1, ?) where c.id = ?
                """).params(longitude, count, pothole).update();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1,2,3", "a,b,c,d", "78.6,17.3,78.4,17.5", "78.4,17.3,200,17.5", "NaN,17.3,78.6,17.5"})
    void refusesABadBox(String box) {
        assertThat(client.get(null, "/api/v1/public/issues?bbox=" + box).status()).isEqualTo(400);
    }

    private List<Long> ids(String path) {
        return client.get(null, path).<List<Number>>read("$.items[*].id").stream().map(Number::longValue).toList();
    }
}
