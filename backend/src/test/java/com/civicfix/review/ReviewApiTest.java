package com.civicfix.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import com.civicfix.issue.domain.IssueAction;
import com.civicfix.issue.domain.IssueStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class ReviewApiTest {

    private static final double LAT = 17.4;
    private static final double LNG = 78.5;
    private static final double METRE = 1 / 110_650.0;

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    private long pothole;
    private long leak; // another department
    private long roads;
    private long asha;
    private long ravi;
    private long admin;
    private long otherAdmin;
    private long superAdmin;
    private long worker;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        leak = client.category("Water leak");
        roads = client.departmentOf(pothole);
        asha = client.citizen();
        ravi = client.citizen();
        admin = client.staff("DEPT_ADMIN", roads);
        otherAdmin = client.staff("DEPT_ADMIN", client.departmentOf(leak));
        superAdmin = client.staff("SUPER_ADMIN", null);
        worker = client.staff("WORKER", roads);
    }

    @Test
    void anIssueGoesFromTheQueueThroughReviewToAWorker() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        assertThat(queue(admin, "?status=REPORTED")).containsExactly(issue);

        var details = details(admin, issue);
        assertThat(details.<List<String>>read("$.actions")).containsExactlyInAnyOrder("REVIEW", "TRANSFER", "MERGE");
        assertThat(details.body()).doesNotContain("Private Name", client.email(asha));
        int photo = details.read("$.reports[0].photos[0].id");

        assertThat(review(admin, issue, 3, "" + photo).status()).isEqualTo(204);
        assertThat(details(admin, issue).<Integer>read("$.issue.severity")).isEqualTo(3);
        assertThat(details(admin, issue).<Boolean>read("$.reports[0].photos[0].approved")).isTrue();
        assertThat(details(admin, issue).<List<Integer>>read("$.workers[*].id")).contains((int) worker);

        assertThat(assign(admin, issue, worker).status()).isEqualTo(204);
        assertThat(queue(admin, "?status=REPORTED,UNDER_REVIEW")).isEmpty();
        assertThat(client.get(admin, "/api/v1/issues?status=ASSIGNED").<String>read("$.items[0].worker"))
                .isEqualTo("WORKER " + worker);

        var timeline = client.get(asha, "/api/v1/issues/" + issue + "/timeline");
        assertThat(timeline.<List<String>>read("$[*].to")).containsExactly("REPORTED", "UNDER_REVIEW", "ASSIGNED");
        assertThat(timeline.body()).doesNotContain("actor", "" + admin);
    }

    @Test
    void anApprovalCanBeTakenBackAndNeedsAPhotoOfThisIssue() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long other = client.report(asha, pothole, LAT + 1, LNG).issueId();
        int photo = details(admin, issue).read("$.reports[0].photos[0].id");

        assertThat(review(admin, other, 2, "" + photo).status()).isEqualTo(400);
        assertThat(status(other)).isEqualTo("REPORTED");
        review(admin, issue, 2, "" + photo);
        review(admin, issue, 2, "");
        assertThat(details(admin, issue).<Boolean>read("$.reports[0].photos[0].approved")).isFalse();
        // Changing a review is not a status change.
        assertThat(timeline(issue)).containsExactly("REPORTED", "UNDER_REVIEW");
    }

    @Test
    void aRejectionNeedsAReasonThatTheReporterCanReadAndCanBeReconsidered() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        assertThat(reject(admin, issue, "Not a public road").status()).isEqualTo(409);
        review(admin, issue, 2, "");
        assertThat(reject(admin, issue, "   ").status()).isEqualTo(400);

        assertThat(reject(admin, issue, "Not a public road").status()).isEqualTo(204);
        assertThat(client.get(asha, "/api/v1/issues/" + issue + "/timeline").<String>read("$[2].note"))
                .isEqualTo("Not a public road");
        assertThat(assign(admin, issue, worker).status()).isEqualTo(409);
        assertThat(review(admin, issue, 2, "").status()).isEqualTo(204);
        assertThat(status(issue)).isEqualTo("UNDER_REVIEW");
    }

    @Test
    void mergingMovesReportsAndPhotosEndsTheTaskAndDeletesNothing() {
        long target = client.report(asha, pothole, LAT, LNG).issueId();
        long issue = client.reportHavingSeen(ravi, pothole, LAT + 10 * METRE, LNG, List.of(target)).issueId();
        long reports = client.reports();
        review(admin, issue, 2, "");
        assign(admin, issue, worker);
        assertThat(details(admin, issue).<List<Integer>>read("$.mergeTargets[*].id")).containsExactly((int) target);
        long seenBefore = version(target);

        assertThat(merge(admin, issue, target).status()).isEqualTo(204);

        assertThat(status(issue)).isEqualTo("CLOSED");
        assertThat(details(admin, issue).<Integer>read("$.issue.mergedIntoId")).isEqualTo((int) target);
        assertThat(details(admin, issue).<List<Object>>read("$.reports")).isEmpty();
        assertThat(activeTasks(issue)).isZero();
        assertThat(client.reports()).isEqualTo(reports);
        assertThat(details(admin, target).<List<Integer>>read("$.reports[*].photos[*].id")).hasSize(2);
        assertThat(details(admin, target).<Integer>read("$.reporters")).isEqualTo(2);
        assertThat(client.get(ravi, "/api/v1/reports/mine").<Integer>read("$.items[0].issueId")).isEqualTo((int) target);
        assertThat(client.get(ravi, "/api/v1/issues/" + target + "/timeline").status()).isEqualTo(200);
        // A screen that shows the target without the new report is outdated.
        assertThat(act(admin, target, "review", seenBefore, "\"severity\":2,\"approvedPhotoIds\":[]").status())
                .isEqualTo(409);
    }

    @Test
    void mergingNeedsTwoOpenIssuesThatTheAdminManages() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long water = client.report(asha, leak, LAT, LNG).issueId();
        long done = client.report(asha, pothole, LAT + 1, LNG).issueId();
        client.setStatus(done, "RESOLVED", null, null);

        assertThat(merge(admin, issue, issue).status()).isEqualTo(400);
        assertThat(merge(admin, issue, done).status()).isEqualTo(409);
        assertThat(merge(admin, issue, Long.MAX_VALUE).status()).isEqualTo(404);
        assertThat(merge(admin, issue, water).status()).isEqualTo(403);
        assertThat(details(admin, issue).<List<Object>>read("$.mergeTargets")).isEmpty();
        assertThat(status(issue)).isEqualTo("REPORTED");

        // Across categories and departments, a super admin may.
        assertThat(merge(superAdmin, issue, water).status()).isEqualTo(204);
        assertThat(details(otherAdmin, water).<List<Object>>read("$.reports")).hasSize(2);
    }

    @Test
    void aReassignmentKeepsOneActiveTaskAndIsInTheTimeline() {
        long issue = assigned();
        long second = client.staff("WORKER", roads);

        assertThat(assign(admin, issue, worker).status()).isEqualTo(400);
        assertThat(assign(admin, issue, second).status()).isEqualTo(204);

        assertThat(activeTasks(issue)).isEqualTo(1);
        assertThat(details(admin, issue).<String>read("$.worker")).isEqualTo("WORKER " + second);
        assertThat(timeline(issue)).containsExactly("REPORTED", "UNDER_REVIEW", "ASSIGNED", "ASSIGNED");
    }

    @Test
    void onlyAnEnabledWorkerOfTheDepartmentCanBeAssigned() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        review(admin, issue, 2, "");
        long elsewhere = client.staff("WORKER", client.departmentOf(leak));
        long away = client.staff("WORKER", roads);
        jdbc.sql("update app_user set enabled = false where id = ?").param(away).update();

        for (long person : new long[] {elsewhere, away, asha, admin, Long.MAX_VALUE}) {
            assertThat(assign(admin, issue, person).status()).isEqualTo(400);
        }
        assertThat(status(issue)).isEqualTo("UNDER_REVIEW");
        assertThat(details(admin, issue).<List<Integer>>read("$.workers[*].id"))
                .contains((int) worker).doesNotContain((int) elsewhere, (int) away);
    }

    /** Through the API, so the rules in IssueAction are really applied. */
    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("everyCombination")
    void theApiAppliesEveryTransitionRule(IssueAction action, IssueStatus from) {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long target = client.report(asha, pothole, LAT + 1, LNG).issueId();
        client.setStatus(issue, from.name(), from == IssueStatus.CLOSED ? "UNVERIFIED" : null, null);

        Result result = switch (action) {
            case REVIEW -> review(admin, issue, 2, "");
            case REJECT -> reject(admin, issue, "Not a public road");
            case ASSIGN -> assign(admin, issue, worker);
            case MERGE -> merge(admin, issue, target);
            case TRANSFER -> transfer(admin, issue, client.departmentOf(leak));
            default -> throw new IllegalArgumentException("Not an admin action");
        };

        assertThat(result.status()).isEqualTo(action.allowedFrom(from) ? 204 : 409);
        assertThat(status(issue)).isEqualTo((action.allowedFrom(from) ? action.to() : from).name());
    }

    static Stream<Arguments> everyCombination() {
        return Stream.of(IssueAction.values()).filter(a -> a.actor() == IssueAction.Actor.ADMIN)
                .flatMap(a -> Stream.of(IssueStatus.values()).map(s -> Arguments.of(a, s)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"review", "reject", "merge", "transfer", "assign", "details", "queue"})
    void wrongRoleAndWrongDepartmentAreRefused(String action) {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long target = client.report(asha, pothole, LAT + 1, LNG).issueId();
        client.setStatus(issue, "UNDER_REVIEW", null, null);
        long disabled = client.staff("DEPT_ADMIN", roads);
        jdbc.sql("update app_user set enabled = false where id = ?").param(disabled).update();

        for (long person : new long[] {asha, worker, otherAdmin, disabled}) {
            Result answer = switch (action) {
                case "review" -> review(person, issue, 2, "");
                case "reject" -> reject(person, issue, "Not a public road");
                case "merge" -> merge(person, issue, target);
                case "transfer" -> transfer(person, issue, client.departmentOf(leak));
                case "assign" -> assign(person, issue, worker);
                case "details" -> details(person, issue);
                default -> client.get(person, "/api/v1/issues?departmentId=" + roads);
            };
            assertThat(answer.status()).isEqualTo(403);
        }
        assertThat(status(issue)).isEqualTo("UNDER_REVIEW");
        assertThat(client.get(null, "/api/v1/issues").status()).isEqualTo(401);
    }

    @Test
    void theQueueShowsOwnDepartmentAndASuperAdminSeesAll() {
        long hole = client.report(asha, pothole, LAT, LNG).issueId();
        long water = client.report(asha, leak, LAT, LNG).issueId();

        assertThat(queue(admin, "?status=REPORTED")).containsExactly(hole);
        assertThat(queue(otherAdmin, "?status=REPORTED")).containsExactly(water);
        assertThat(queue(superAdmin, "?status=REPORTED")).containsExactly(hole, water); // more dangerous
        assertThat(queue(superAdmin, "?status=REPORTED&sort=dueAt")).containsExactly(water, hole); // 24 h before 72 h
        assertThat(queue(superAdmin, "?status=REPORTED&departmentId=" + roads)).containsExactly(hole);
        assertThat(client.get(admin, "/api/v1/issues?sort=severity").status()).isEqualTo(400);
    }

    @Test
    void timelineAndPhotosAreForReportersAndTheIssuesAdmins() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        int photo = details(admin, issue).read("$.reports[0].photos[0].id");

        for (String path : List.of("/api/v1/issues/" + issue + "/timeline", "/api/v1/images/" + photo)) {
            assertThat(client.get(asha, path).status()).isEqualTo(200);
            assertThat(client.get(admin, path).status()).isEqualTo(200);
            assertThat(client.get(superAdmin, path).status()).isEqualTo(200);
            assertThat(client.get(ravi, path).status()).isEqualTo(404);
            assertThat(client.get(worker, path).status()).isEqualTo(404);
            assertThat(client.get(otherAdmin, path).status()).isEqualTo(404);
        }
    }

    @RepeatedTest(3)
    void twoAdminsAssigningAtOnceGiveOneTask() throws Exception {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        review(admin, issue, 2, "");
        long version = version(issue);
        long second = client.staff("WORKER", roads);

        List<Integer> answers = together(
                () -> act(admin, issue, "assign", version, "\"workerId\":" + worker).status(),
                () -> act(superAdmin, issue, "assign", version, "\"workerId\":" + second).status());

        assertThat(answers).containsExactlyInAnyOrder(204, 409);
        assertThat(activeTasks(issue)).isEqualTo(1);
        assertThat(timeline(issue)).containsExactly("REPORTED", "UNDER_REVIEW", "ASSIGNED");
    }

    @RepeatedTest(3)
    void twoReassignmentsAtOnceAlsoGiveOneConflict() throws Exception {
        long issue = assigned();
        long version = version(issue);
        long second = client.staff("WORKER", roads);
        long third = client.staff("WORKER", roads);

        assertThat(together(
                () -> act(admin, issue, "assign", version, "\"workerId\":" + second).status(),
                () -> act(superAdmin, issue, "assign", version, "\"workerId\":" + third).status()))
                .containsExactlyInAnyOrder(204, 409);
        assertThat(activeTasks(issue)).isEqualTo(1);
    }

    @RepeatedTest(3)
    void oppositeMergesAtOnceLeaveOneIssueOpen() throws Exception {
        long a = client.report(asha, pothole, LAT, LNG).issueId();
        long b = client.report(ravi, pothole, LAT + 1, LNG).issueId();
        long versionA = version(a);
        long versionB = version(b);

        assertThat(together(
                () -> act(admin, a, "merge", versionA, "\"targetIssueId\":" + b).status(),
                () -> act(superAdmin, b, "merge", versionB, "\"targetIssueId\":" + a).status()))
                .containsExactlyInAnyOrder(204, 409);
        assertThat(List.of(status(a), status(b))).containsExactlyInAnyOrder("REPORTED", "CLOSED");
    }

    @RepeatedTest(5)
    void joiningWhileTheIssueIsMergedAwayLosesNoReport() throws Exception {
        long target = client.report(asha, pothole, LAT + 1, LNG).issueId();
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        long version = version(issue);

        List<Integer> answers = together(
                () -> client.join(ravi, pothole, LAT, LNG, issue).status(),
                () -> act(admin, issue, "merge", version, "\"targetIssueId\":" + target).status());

        // Either the join came first and its report moved along, or it was told to choose again.
        assertThat(answers.get(0)).isIn(201, 409);
        assertThat(answers.get(1)).isEqualTo(204);
        assertThat(jdbc.sql("select count(*) from report where issue_id = ?").param(issue)
                .query(Long.class).single()).isZero();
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

    private long assigned() {
        long issue = client.report(asha, pothole, LAT, LNG).issueId();
        review(admin, issue, 2, "");
        assign(admin, issue, worker);
        return issue;
    }

    private Result review(long user, long issue, int severity, String photoIds) {
        return act(user, issue, "review", version(issue),
                "\"severity\":" + severity + ",\"approvedPhotoIds\":[" + photoIds + "]");
    }

    private Result reject(long user, long issue, String reason) {
        return act(user, issue, "reject", version(issue), "\"reason\":\"" + reason + "\"");
    }

    private Result merge(long user, long issue, long target) {
        return act(user, issue, "merge", version(issue), "\"targetIssueId\":" + target);
    }

    private Result transfer(long user, long issue, long department) {
        return act(user, issue, "transfer", version(issue), "\"reason\":\"Not our work\",\"departmentId\":" + department);
    }

    private Result assign(long user, long issue, long workerId) {
        return act(user, issue, "assign", version(issue), "\"workerId\":" + workerId);
    }

    private Result act(long user, long issue, String action, long version, String fields) {
        return client.post(user, "/api/v1/issues/" + issue + "/" + action,
                "{\"version\":" + version + "," + fields + "}");
    }

    private Result details(long user, long issue) {
        return client.get(user, "/api/v1/issues/" + issue);
    }

    private List<Long> queue(long user, String query) {
        return client.get(user, "/api/v1/issues" + query).<List<Number>>read("$.items[*].issue.id").stream()
                .map(Number::longValue).toList();
    }

    private long version(long issue) {
        return jdbc.sql("select version from civic_issue where id = ?").param(issue).query(Long.class).single();
    }

    private String status(long issue) {
        return jdbc.sql("select status from civic_issue where id = ?").param(issue).query(String.class).single();
    }

    private List<String> timeline(long issue) {
        return jdbc.sql("select to_status from status_history where issue_id = ? order by id").param(issue)
                .query(String.class).list();
    }

    private long activeTasks(long issue) {
        return jdbc.sql("select count(*) from assignment where issue_id = ? and ended_at is null").param(issue)
                .query(Long.class).single();
    }
}
