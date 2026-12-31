package com.civicfix.workforce;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.IssueJourney;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class RepairLocationTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;
    private static final double METRE = 1 / 110_650.0; // of latitude

    @Autowired
    ReportTestClient client;

    @Autowired
    IssueJourney journey;

    private long asha;
    private long admin;
    private long worker;
    private long issue;

    @BeforeEach
    void setUp() {
        client.clearMap();
        long pothole = client.category("Pothole");
        asha = client.citizen();
        admin = client.staff("DEPT_ADMIN", client.departmentOf(pothole));
        worker = client.staff("WORKER", client.departmentOf(pothole));
        issue = client.report(asha, pothole, LAT, LNG).issueId();
        journey.review(admin, issue, 2);
        journey.assign(admin, issue, worker);
        journey.start(worker, issue);
    }

    @ParameterizedTest(name = "{0} m away, accurate to {1} m: far {2}")
    @CsvSource({"10,8,false", "95,5,false", "150,60,false", "150,10,true", "3000,20,true", "3000,5000,false"})
    void onlyAClearDistanceIsAWarningAndNothingIsRefused(int metres, int accuracy, boolean far) {
        assertThat(resolve(LAT + metres * METRE, LNG, accuracy).status()).isEqualTo(204);

        var details = client.get(admin, "/api/v1/issues/" + issue);
        assertThat(details.<Boolean>read("$.repairLocation.far")).isEqualTo(far);
        assertThat(details.<Integer>read("$.repairLocation.distanceM")).isBetween(metres - 2, metres + 2);
        assertThat(client.get(admin, "/api/v1/issues?status=RESOLVED")
                .<Boolean>read("$.items[0].repairLocation.far")).isEqualTo(far);
        // The reporters judge the photo, not the worker's phone.
        assertThat(client.get(asha, "/api/v1/issues/" + issue + "/verification").body())
                .contains("afterPhotoIds").doesNotContain("istance", "ocation");
    }

    @Test
    void aMissingLocationIsFine() {
        assertThat(journey.resolve(worker, issue).status()).isEqualTo(204);
        assertThat(client.get(admin, "/api/v1/issues/" + issue).<Object>read("$.repairLocation")).isNull();
    }

    @Test
    void anIncompleteLocationCountsAsMissing() {
        assertThat(journey.resolve(worker, issue, "latitude", LAT).status()).isEqualTo(204);
        assertThat(client.get(admin, "/api/v1/issues/" + issue).<Object>read("$.repairLocation")).isNull();
    }

    @Test
    void theWarningBelongsToOneRepair() {
        resolve(LAT + 1, LNG, 10);
        journey.dispute(asha, issue);
        journey.assign(admin, issue, worker);
        journey.start(worker, issue);
        resolve(LAT, LNG, 10);
        assertThat(client.get(admin, "/api/v1/issues/" + issue).<Boolean>read("$.repairLocation.far")).isFalse();
    }

    private Result resolve(double latitude, double longitude, int accuracy) {
        return journey.resolve(worker, issue, "latitude", latitude, "longitude", longitude, "accuracyM", accuracy);
    }
}
