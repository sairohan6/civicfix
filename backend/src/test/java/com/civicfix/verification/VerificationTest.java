package com.civicfix.verification;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.MutableClock;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import com.civicfix.verification.domain.VerificationService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** From a worker's first step to the reporters' verdict, through the real API. */
@IntegrationTest
class VerificationTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;

    @Autowired
    ReportTestClient client;

    @Autowired
    VerificationService verifications;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private long pothole;
    private long roads;
    private long admin;
    private long worker;

    @BeforeEach
    void setUp() {
        client.clearMap();
        clock.reset();
        pothole = client.category("Pothole");
        roads = client.departmentOf(pothole);
        admin = client.staff("DEPT_ADMIN", roads);
        worker = client.staff("WORKER", roads);
    }

    @AfterEach
    void realTime() {
        clock.reset();
    }

    // The worker

    @Test
    void aWorkerStartsAndResolvesTheirTask() {
        long asha = client.citizen();
        long issue = assigned(List.of(asha));

        assertThat(tasks(worker)).containsExactly(issue);
        var task = client.get(worker, "/api/v1/worker/tasks/" + issue);
        assertThat(task.<String>read("$.reports[0].description")).isEqualTo("Something here needs fixing");
        assertThat(task.body()).doesNotContain("Private Name", client.email(asha));
        int photo = task.read("$.reports[0].photoIds[0]");
        assertThat(client.get(worker, "/api/v1/images/" + photo).status()).isEqualTo(200);

        assertThat(resolve(worker, issue, 1).status()).isEqualTo(409); // not started
        assertThat(start(worker, issue).status()).isEqualTo(204);
        assertThat(start(worker, issue).status()).isEqualTo(409);
        assertThat(resolve(worker, issue, 0).status()).isEqualTo(400); // no after-photo
        assertThat(resolve(worker, issue, 4).status()).isEqualTo(400);
        assertThat(resolve(worker, issue, 1).status()).isEqualTo(204);

        assertThat(state(issue)).isEqualTo("RESOLVED null");
        assertThat(tasks(worker)).isEmpty();
        // The task is over, so the reporters' photos are no longer the worker's business.
        assertThat(client.get(worker, "/api/v1/images/" + photo).status()).isEqualTo(404);
        assertThat(history(issue)).containsExactly("REPORTED", "UNDER_REVIEW", "ASSIGNED", "IN_PROGRESS", "RESOLVED");
    }

    @Test
    void onlyTheAssignedWorkerWorksOnAnIssue() {
        long asha = client.citizen();
        long issue = assigned(List.of(asha));
        long colleague = client.staff("WORKER", roads);

        for (long person : new long[] {asha, admin, colleague, client.staff("SUPER_ADMIN", null)}) {
            assertThat(start(person, issue).status()).isEqualTo(403);
            assertThat(resolve(person, issue, 1).status()).isEqualTo(403);
            assertThat(client.get(person, "/api/v1/worker/tasks/" + issue).status()).isEqualTo(403);
        }
        assertThat(client.get(asha, "/api/v1/worker/tasks").status()).isEqualTo(403);
        assertThat(client.get(null, "/api/v1/worker/tasks").status()).isEqualTo(401);
        assertThat(state(issue)).isEqualTo("ASSIGNED null");
    }

    @Test
    void workInProgressCanBeGivenToSomeoneElseWhoStartsAgain() {
        long issue = assigned(List.of(client.citizen()));
        start(worker, issue);
        long colleague = client.staff("WORKER", roads);

        assertThat(assign(issue, colleague).status()).isEqualTo(204);

        assertThat(resolve(worker, issue, 1).status()).isEqualTo(403);
        assertThat(start(colleague, issue).status()).isEqualTo(204);
        assertThat(resolve(colleague, issue, 1).status()).isEqualTo(204);
    }

    // The vote

    @ParameterizedTest(name = "{1} of {0} reporters confirm")
    @CsvSource({"1,1,true", "2,1,false", "2,2,true", "3,1,false", "3,2,true", "4,2,false", "4,3,true"})
    void moreThanHalfOfTheReportersCloseItAsVerified(int reporters, int confirmations, boolean closed) {
        List<Long> people = citizens(reporters);
        long issue = resolved(people);

        for (int i = 0; i < confirmations; i++) {
            assertThat(state(issue)).isEqualTo("RESOLVED null");
            assertThat(confirm(people.get(i), issue, 1).status()).isEqualTo(204);
        }

        assertThat(state(issue)).isEqualTo(closed ? "CLOSED CITIZEN_VERIFIED" : "RESOLVED null");
    }

    @Test
    void severalReportsByOnePersonAreOneVoter() {
        long asha = client.citizen();
        long ravi = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long second = client.report(asha, pothole, LAT + 1, LNG).issueId();
        client.join(ravi, pothole, LAT, LNG, issue);
        client.post(admin, "/api/v1/issues/" + second + "/merge",
                "{\"version\":" + version(second) + ",\"targetIssueId\":" + issue + "}");
        repair(issue);

        var seen = fix(asha, issue);
        assertThat(seen.<Integer>read("$.votes.voters")).isEqualTo(2);
        confirm(asha, issue, 1);
        assertThat(state(issue)).isEqualTo("RESOLVED null");
    }

    @Test
    void oneDisputeReopensTheIssueWithAFreshDeadline() {
        List<Long> people = citizens(3);
        long issue = resolved(people);
        confirm(people.get(0), issue, 1);
        clock.advance(Duration.ofDays(2));

        assertThat(dispute(people.get(1), issue, 1, 1).status()).isEqualTo(204);

        assertThat(state(issue)).isEqualTo("UNDER_REVIEW null");
        assertThat(jdbc.sql("select reopen_count from civic_issue where id = ?").param(issue)
                .query(Integer.class).single()).isEqualTo(1);
        Instant due = jdbc.sql("select due_at from civic_issue where id = ?").param(issue)
                .query((row, n) -> row.getTimestamp(1).toInstant()).single();
        assertThat(due).isBetween(clock.instant().plus(Duration.ofHours(71)), clock.instant().plus(Duration.ofHours(73)));
        assertThat(votes(issue)).isEqualTo(2); // kept on record

        var details = client.get(admin, "/api/v1/issues/" + issue);
        assertThat(details.<String>read("$.disputes[0].comment")).isEqualTo("Still broken");
        assertThat(details.<List<String>>read("$.actions")).contains("ASSIGN", "REJECT");
        int photo = details.read("$.disputes[0].photoIds[0]");
        assertThat(client.get(admin, "/api/v1/images/" + photo).status()).isEqualTo(200);
        assertThat(client.get(people.get(0), "/api/v1/images/" + photo).status()).isEqualTo(404);
        // Other reporters read that it was disputed, but not the comment.
        assertThat(client.get(people.get(0), "/api/v1/issues/" + issue + "/timeline").body())
                .contains("not fixed").doesNotContain("Still broken");
    }

    @Test
    void aSecondRepairStartsANewVote() {
        List<Long> people = citizens(2);
        long issue = resolved(people);
        confirm(people.get(0), issue, 1);
        dispute(people.get(1), issue, 1, 1);
        assign(issue, worker);
        assertThat(client.get(worker, "/api/v1/worker/tasks/" + issue).<List<Object>>read("$.disputes")).hasSize(1);
        start(worker, issue);
        resolve(worker, issue, 1);

        var fix = fix(people.get(0), issue);
        assertThat(fix.<Integer>read("$.round")).isEqualTo(2);
        assertThat(fix.<Integer>read("$.votes.confirmed")).isZero();
        assertThat(fix.<Object>read("$.myAnswer")).isNull();
        assertThat(fix.<List<Object>>read("$.afterPhotoIds")).hasSize(1);
        // A screen that still shows the first repair cannot judge the second.
        assertThat(confirm(people.get(0), issue, 1).status()).isEqualTo(409);
        confirm(people.get(0), issue, 2);
        confirm(people.get(1), issue, 2);
        assertThat(state(issue)).isEqualTo("CLOSED CITIZEN_VERIFIED");
    }

    @Test
    void anAnswerIsFinalForItsRound() {
        List<Long> people = citizens(3);
        long issue = resolved(people);
        confirm(people.get(0), issue, 1);

        assertThat(confirm(people.get(0), issue, 1).status()).isEqualTo(409);
        assertThat(dispute(people.get(0), issue, 1, 1).status()).isEqualTo(409);
        assertThat(state(issue)).isEqualTo("RESOLVED null");
        assertThat(votes(issue)).isEqualTo(1);
    }

    @Test
    void aDisputeNeedsAPhoto() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));
        assertThat(dispute(asha, issue, 1, 0).status()).isEqualTo(400);
        assertThat(state(issue)).isEqualTo("RESOLVED null");
    }

    @Test
    void onlyCitizensWhoReportedItMayAnswer() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));

        for (long person : new long[] {client.citizen(), worker, admin}) {
            assertThat(confirm(person, issue, 1).status()).isEqualTo(403);
            assertThat(dispute(person, issue, 1, 1).status()).isEqualTo(403);
            assertThat(client.get(person, "/api/v1/issues/" + issue + "/verification").status()).isEqualTo(404);
        }
        assertThat(state(issue)).isEqualTo("RESOLVED null");
    }

    @Test
    void staffWhoReportedNeitherVoteNorCount() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha, worker));

        assertThat(fix(worker, issue).<Boolean>read("$.mayAnswer")).isFalse();
        assertThat(confirm(worker, issue, 1).status()).isEqualTo(403);
        assertThat(fix(asha, issue).<Integer>read("$.votes.voters")).isEqualTo(1);
        confirm(asha, issue, 1);
        assertThat(state(issue)).isEqualTo("CLOSED CITIZEN_VERIFIED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"REPORTED", "UNDER_REVIEW", "ASSIGNED", "IN_PROGRESS", "CLOSED", "REJECTED"})
    void answersCountOnlyWhileTheIssueWaitsForThem(String status) {
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        client.setStatus(issue, status, status.equals("CLOSED") ? "UNVERIFIED" : null, null);

        assertThat(confirm(asha, issue, 0).status()).isEqualTo(409);
        assertThat(dispute(asha, issue, 0, 1).status()).isEqualTo(409);
        assertThat(votes(issue)).isZero();
    }

    // At the same moment

    @RepeatedTest(5)
    void twoConfirmationsAtOnceAreBothCounted() throws Exception {
        List<Long> people = citizens(3);
        long issue = resolved(people);

        assertThat(together(
                () -> confirm(people.get(0), issue, 1).status(),
                () -> confirm(people.get(1), issue, 1).status())).containsExactly(204, 204);

        // Counted without a lock, each would see 1 of 3 and the issue would stay open.
        assertThat(state(issue)).isEqualTo("CLOSED CITIZEN_VERIFIED");
        assertThat(history(issue)).endsWith("RESOLVED", "CLOSED");
    }

    @RepeatedTest(5)
    void theDecidingConfirmationAndADisputeCannotBothWin() throws Exception {
        List<Long> people = citizens(3);
        long issue = resolved(people);
        confirm(people.get(0), issue, 1);

        List<Integer> answers = together(
                () -> confirm(people.get(1), issue, 1).status(),
                () -> dispute(people.get(2), issue, 1, 1).status());

        assertThat(answers).containsExactlyInAnyOrder(204, 409);
        assertThat(state(issue)).isEqualTo(
                answers.get(0) == 204 ? "CLOSED CITIZEN_VERIFIED" : "UNDER_REVIEW null");
        assertThat(votes(issue)).isEqualTo(2);
    }

    @RepeatedTest(3)
    void aDoubleTapIsOneVote() throws Exception {
        List<Long> people = citizens(3);
        long issue = resolved(people);

        assertThat(together(
                () -> confirm(people.get(0), issue, 1).status(),
                () -> confirm(people.get(0), issue, 1).status())).containsExactlyInAnyOrder(204, 409);
        assertThat(state(issue)).isEqualTo("RESOLVED null");
    }

    // Silence

    @Test
    void afterSevenDaysOfSilenceItClosesAsNotVerified() {
        List<Long> people = citizens(3);
        long issue = resolved(people);
        confirm(people.get(0), issue, 1); // one of three is no majority

        clock.advance(Duration.ofDays(7).minusMinutes(5));
        verifications.closeUnanswered();
        assertThat(state(issue)).isEqualTo("RESOLVED null");

        clock.advance(Duration.ofMinutes(10));
        verifications.closeUnanswered();
        verifications.closeUnanswered();
        assertThat(state(issue)).isEqualTo("CLOSED UNVERIFIED");
        assertThat(history(issue)).endsWith("RESOLVED", "CLOSED").doesNotHaveDuplicates();
        assertThat(jdbc.sql("select actor_id is null from status_history where issue_id = ? and to_status = 'CLOSED'")
                .param(issue).query(Boolean.class).single()).isTrue();
        assertThat(confirm(people.get(1), issue, 1).status()).isEqualTo(409);
    }

    @Test
    void theWindowStartsAgainAfterASecondRepair() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));
        clock.advance(Duration.ofDays(6));
        dispute(asha, issue, 1, 1);
        clock.advance(Duration.ofDays(2));
        verifications.closeUnanswered();
        assertThat(state(issue)).isEqualTo("UNDER_REVIEW null"); // open work never expires

        assign(issue, worker);
        start(worker, issue);
        resolve(worker, issue, 1);
        clock.advance(Duration.ofDays(6));
        verifications.closeUnanswered();
        assertThat(state(issue)).isEqualTo("RESOLVED null");
        clock.advance(Duration.ofDays(2));
        verifications.closeUnanswered();
        assertThat(state(issue)).isEqualTo("CLOSED UNVERIFIED");
    }

    @RepeatedTest(3)
    void twoServersClosingAtOnceCloseItOnce() throws Exception {
        long issue = resolved(citizens(1));
        clock.advance(Duration.ofDays(8));
        Callable<Integer> job = () -> {
            verifications.closeUnanswered();
            return 0;
        };
        together(job, job);
        assertThat(state(issue)).isEqualTo("CLOSED UNVERIFIED");
        assertThat(history(issue)).doesNotHaveDuplicates();
    }

    // A sign that the repair failed

    @Test
    void aNewReportAtARepairedPlaceIsShownToTheAdminOnBothIssues() {
        long repaired = resolved(citizens(1));
        long ravi = client.citizen();
        long fresh = client.report(ravi, pothole, LAT, LNG).issueId();
        long elsewhere = client.report(ravi, pothole, LAT + 1, LNG).issueId();
        long otherKind = client.report(ravi, client.category("Fallen"), LAT, LNG).issueId();

        assertThat(fresh).isNotEqualTo(repaired);
        assertThat(hint(fresh, "mayBeFailedFixOf")).containsExactly((int) repaired);
        assertThat(hint(repaired, "newReportsNearby")).containsExactly((int) fresh);
        assertThat(hint(elsewhere, "mayBeFailedFixOf")).isEmpty();
        assertThat(hint(otherKind, "mayBeFailedFixOf")).isEmpty();
        assertThat(client.get(admin, "/api/v1/issues?status=REPORTED")
                .<List<Integer>>read("$.items[?(@.issue.id == " + fresh + ")].mayBeFailedFixOf[*]"))
                .containsExactly((int) repaired);
        assertThat(state(repaired)).isEqualTo("RESOLVED null"); // only a hint
    }

    @Test
    void anIssueFromBeforeTheRepairIsNoSignOfFailure() {
        long asha = client.citizen();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long older = client.reportHavingSeen(client.citizen(), pothole, LAT, LNG, List.of(issue)).issueId();
        repair(issue);
        assertThat(hint(older, "mayBeFailedFixOf")).isEmpty();
    }

    // Photos in public

    @Test
    void thePublicMapShowsApprovedPhotosOnly() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));
        var details = client.get(admin, "/api/v1/issues/" + issue);
        int before = details.read("$.reports[0].photos[0].id");
        int after = details.read("$.afterPhotos[0].id");
        assertThat(publicPhotos(issue)).isEmpty();
        for (int photo : new int[] {before, after}) {
            assertThat(client.get(null, "/api/v1/public/photos/" + photo).status()).isEqualTo(404);
            assertThat(client.get(null, "/api/v1/images/" + photo).status()).isEqualTo(401);
        }

        assertThat(approve(admin, issue, after).status()).isEqualTo(204);
        assertThat(publicPhotos(issue)).containsExactly(after);
        assertThat(client.get(null, "/api/v1/public/photos/" + after).status()).isEqualTo(200);
        assertThat(client.get(null, "/api/v1/public/photos/" + before).status()).isEqualTo(404);

        assertThat(approve(admin, issue).status()).isEqualTo(204);
        assertThat(publicPhotos(issue)).isEmpty();
        assertThat(client.get(null, "/api/v1/public/photos/" + after).status()).isEqualTo(404);
        assertThat(approve(asha, issue, after).status()).isEqualTo(403);
        assertThat(approve(client.staff("DEPT_ADMIN", client.departmentOf(client.category("Water leak"))), issue, after)
                .status()).isEqualTo(403);
    }

    @Test
    void photosOfADisputedRepairAndOfRejectedIssuesLeaveTheMap() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));
        int after = client.get(admin, "/api/v1/issues/" + issue).read("$.afterPhotos[0].id");
        approve(admin, issue, after);
        dispute(asha, issue, 1, 1);
        assertThat(publicPhotos(issue)).isEmpty();
        int disputed = client.get(admin, "/api/v1/issues/" + issue).read("$.disputes[0].photoIds[0]");
        assertThat(approve(admin, issue, disputed).status()).isEqualTo(400);

        client.setStatus(issue, "REJECTED", null, null);
        assertThat(client.get(null, "/api/v1/public/photos/" + after).status()).isEqualTo(404);
    }

    @Test
    void mergingAReopenedIssueLeavesItsRepairBehind() {
        long asha = client.citizen();
        long issue = resolved(List.of(asha));
        dispute(asha, issue, 1, 1);
        long target = client.report(client.citizen(), pothole, LAT + 1, LNG).issueId();

        assertThat(client.post(admin, "/api/v1/issues/" + issue + "/merge",
                "{\"version\":" + version(issue) + ",\"targetIssueId\":" + target + "}").status()).isEqualTo(204);

        var details = client.get(admin, "/api/v1/issues/" + target);
        assertThat(details.<List<Object>>read("$.reports[*].photos[*]")).hasSize(2);
        assertThat(details.<List<Object>>read("$.disputes")).isEmpty();
        assertThat(jdbc.sql("select count(*) from image where issue_id = ? and kind <> 'REPORT'").param(target)
                .query(Long.class).single()).isZero();
    }

    private List<Long> citizens(int count) {
        return Stream.generate(client::citizen).limit(count).toList();
    }

    private long assigned(List<Long> reporters) {
        long issue = client.report(reporters.getFirst(), pothole, LAT, LNG).issueId();
        reporters.stream().skip(1).forEach(person ->
                assertThat(client.join(person, pothole, LAT, LNG, issue).status()).isEqualTo(201));
        reviewAndAssign(issue);
        return issue;
    }

    private long resolved(List<Long> reporters) {
        long issue = assigned(reporters);
        start(worker, issue);
        assertThat(resolve(worker, issue, 1).status()).isEqualTo(204);
        return issue;
    }

    private void repair(long issue) {
        reviewAndAssign(issue);
        start(worker, issue);
        assertThat(resolve(worker, issue, 1).status()).isEqualTo(204);
    }

    private void reviewAndAssign(long issue) {
        client.post(admin, "/api/v1/issues/" + issue + "/review",
                "{\"version\":" + version(issue) + ",\"severity\":2,\"approvedPhotoIds\":[]}");
        assertThat(assign(issue, worker).status()).isEqualTo(204);
    }

    private Result assign(long issue, long person) {
        return client.post(admin, "/api/v1/issues/" + issue + "/assign",
                "{\"version\":" + version(issue) + ",\"workerId\":" + person + "}");
    }

    private Result start(long person, long issue) {
        return client.post(person, "/api/v1/issues/" + issue + "/start", "{\"version\":" + version(issue) + "}");
    }

    private Result resolve(long person, long issue, int photos) {
        return client.form(person, "/api/v1/issues/" + issue + "/resolve", photos, "version", version(issue));
    }

    private Result confirm(long person, long issue, int round) {
        return client.form(person, "/api/v1/issues/" + issue + "/verification", 0, "round", round, "confirmed", true);
    }

    private Result dispute(long person, long issue, int round, int photos) {
        return client.form(person, "/api/v1/issues/" + issue + "/verification", photos,
                "round", round, "confirmed", false, "comment", "Still broken");
    }

    private Result fix(long person, long issue) {
        return client.get(person, "/api/v1/issues/" + issue + "/verification");
    }

    private Result approve(long person, long issue, Integer... photos) {
        return client.post(person, "/api/v1/issues/" + issue + "/photos",
                "{\"version\":" + version(issue) + ",\"approvedPhotoIds\":" + List.of(photos) + "}");
    }

    private List<Integer> publicPhotos(long issue) {
        return client.get(null, "/api/v1/public/issues?bbox=78.4,17.3,78.6,17.5")
                .read("$.items[?(@.id == " + issue + ")].photos[*].id");
    }

    private List<Integer> hint(long issue, String name) {
        return client.get(admin, "/api/v1/issues/" + issue).read("$." + name);
    }

    private List<Long> tasks(long person) {
        return client.get(person, "/api/v1/worker/tasks").<List<Number>>read("$[*].id").stream()
                .map(Number::longValue).toList();
    }

    private String state(long issue) {
        return jdbc.sql("select status || ' ' || coalesce(closure_reason, 'null') from civic_issue where id = ?")
                .param(issue).query(String.class).single();
    }

    private long version(long issue) {
        return jdbc.sql("select version from civic_issue where id = ?").param(issue).query(Long.class).single();
    }

    private long votes(long issue) {
        return jdbc.sql("select count(*) from verification where issue_id = ?").param(issue).query(Long.class).single();
    }

    private List<String> history(long issue) {
        return jdbc.sql("select to_status from status_history where issue_id = ? order by id").param(issue)
                .query(String.class).list();
    }

    @SafeVarargs
    private static List<Integer> together(Callable<Integer>... actions) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(actions.length)) {
            var running = Stream.of(actions).map(a -> pool.submit(() -> {
                start.await();
                return a.call();
            })).toList();
            start.countDown();
            List<Integer> answers = new ArrayList<>();
            for (var one : running) {
                answers.add(one.get());
            }
            return answers;
        }
    }
}
