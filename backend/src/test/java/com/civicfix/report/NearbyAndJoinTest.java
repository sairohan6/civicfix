package com.civicfix.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.issue.domain.IssueStatus;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class NearbyAndJoinTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;
    /** One degree of latitude is about 110.6 km here. */
    private static final double METRE = 1 / 110_650.0;

    @Autowired
    ReportTestClient client;

    private long pothole; // radius 20 m
    private long garbage; // radius 50 m
    private long asha;
    private long ravi;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        garbage = client.category("Uncollected");
        asha = client.citizen();
        ravi = client.citizen();
    }

    @Test
    void eachCategoryUsesItsOwnRadius() {
        long hole = client.report(asha, pothole, LAT, LNG).issueId();
        long bin = client.report(asha, garbage, LAT, LNG).issueId();

        assertThat(nearby(ravi, pothole, LAT + 15 * METRE)).containsExactly(hole);
        assertThat(nearby(ravi, pothole, LAT + 25 * METRE)).isEmpty();
        assertThat(nearby(ravi, garbage, LAT + 45 * METRE)).containsExactly(bin);
        assertThat(nearby(ravi, garbage, LAT + 55 * METRE)).isEmpty();
    }

    @Test
    void nearestComesFirstWithWhatACitizenNeedsAndNothingPrivate() {
        long far = client.report(asha, pothole, LAT, LNG).issueId();
        long near = client.reportHavingSeen(asha, pothole, LAT + 12 * METRE, LNG, List.of(far)).issueId();
        client.join(ravi, pothole, LAT, LNG, far);

        var response = client.get(ravi, path(pothole, LAT + 15 * METRE));

        assertThat(response.<List<Integer>>read("$.sameCategory[*].id")).containsExactly((int) near, (int) far);
        assertThat(response.<List<Integer>>read("$.sameCategory[*].distanceM")).containsExactly(3, 15);
        assertThat(response.<List<Integer>>read("$.sameCategory[*].reporters")).containsExactly(1, 2);
        assertThat(response.<List<Boolean>>read("$.sameCategory[*].reportedByMe")).containsExactly(false, true);
        assertThat(response.<java.util.Map<String, Object>>read("$.sameCategory[0]")).containsOnlyKeys(
                "id", "categoryId", "category", "status", "distanceM", "reportedAt", "reporters", "reportedByMe");
    }

    @Test
    void otherCategoriesWithin15MetresAreAHintThatNeverBlocks() {
        long hole = client.report(asha, pothole, LAT, LNG).issueId();
        long tooFar = client.report(asha, client.category("Water leak"), LAT - 16 * METRE, LNG).issueId();

        var near = client.get(ravi, path(garbage, LAT));
        assertThat(near.<List<Integer>>read("$.sameCategory[*].id")).isEmpty();
        assertThat(near.<List<Integer>>read("$.otherCategories[*].id")).containsExactly((int) hole);
        assertThat(near.<List<Integer>>read("$.otherCategories[*].categoryId")).containsExactly((int) pothole);
        assertThat(client.get(ravi, path(garbage, LAT + 16 * METRE)).<List<Integer>>read("$.otherCategories[*].id"))
                .doesNotContain((int) hole, (int) tooFar);

        assertThat(client.report(ravi, garbage, LAT, LNG).status()).isEqualTo(201);
        // After switching category, the server asks about the issue as usual.
        assertThat(client.report(ravi, pothole, LAT, LNG).candidateIds()).containsExactly(hole);
        client.setStatus(hole, "RESOLVED", null, null);
        assertThat(client.get(ravi, path(garbage, LAT)).<List<Integer>>read("$.otherCategories[*].id")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(IssueStatus.class)
    void onlyOpenIssuesAreSuggestedAndJoinable(IssueStatus status) {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        client.setStatus(issue, status.name(), status == IssueStatus.CLOSED ? "CITIZEN_VERIFIED" : null, null);
        boolean open = IssueStatus.OPEN.contains(status);

        assertThat(nearby(ravi, pothole, LAT).contains(issue)).isEqualTo(open);
        assertThat(client.join(ravi, pothole, LAT, LNG, issue).status()).isEqualTo(open ? 201 : 409);
    }

    @Test
    void joiningAddsAReportToTheSameIssue() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long issuesBefore = client.openIssues();

        var joined = client.join(ravi, pothole, LAT + 10 * METRE, LNG, issue);

        assertThat(joined.status()).isEqualTo(201);
        assertThat(joined.issueId()).isEqualTo(issue);
        assertThat(client.openIssues()).isEqualTo(issuesBefore);
        assertThat(client.get(ravi, "/api/v1/reports/mine").<Integer>read("$.items[0].issueId")).isEqualTo((int) issue);
    }

    @Test
    void joiningNeedsTheSameCategoryAndPlace() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long reports = client.reports();

        assertThat(client.join(ravi, pothole, LAT + 0.01, LNG, issue).status()).isEqualTo(409);
        assertThat(client.join(ravi, garbage, LAT, LNG, issue).status()).isEqualTo(409);
        assertThat(client.join(ravi, pothole, LAT, LNG, Long.MAX_VALUE).candidateIds()).containsExactly(issue);
        assertThat(client.reports()).isEqualTo(reports);
    }

    @Test
    void onePersonCannotJoinTheSameIssueTwice() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();

        assertThat(client.join(asha, pothole, LAT, LNG, issue).status()).isEqualTo(409);
        assertThat(client.join(ravi, pothole, LAT, LNG, issue).status()).isEqualTo(201);
        assertThat(client.join(ravi, pothole, LAT, LNG, issue).status()).isEqualTo(409);
    }

    @Test
    void nearbyNeedsASessionAndAValidPlace() {
        assertThat(client.get(null, path(pothole, LAT)).status()).isEqualTo(401);
        assertThat(client.get(ravi, path(pothole, 91)).status()).isEqualTo(400);
        assertThat(client.get(ravi, path(pothole, Double.NaN)).status()).isEqualTo(400);
        assertThat(client.get(ravi, "/api/v1/issues/nearby?lat=1").status()).isEqualTo(400);
    }

    private List<Long> nearby(long user, long category, double lat) {
        return client.get(user, path(category, lat)).<List<Number>>read("$.sameCategory[*].id").stream()
                .map(Number::longValue).toList();
    }

    private static String path(long category, double lat) {
        return "/api/v1/issues/nearby?lat=" + lat + "&lng=" + LNG + "&categoryId=" + category;
    }
}
