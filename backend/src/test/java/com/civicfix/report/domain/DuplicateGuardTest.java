package com.civicfix.report.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The specification of {@link DuplicateGuard#check}. */
@IntegrationTest
class DuplicateGuardTest {

    private static final double LAT = 17.45;
    private static final double LNG = 78.45;

    @Autowired
    ReportTestClient client;

    @Autowired
    DuplicateGuard guard;

    @Autowired
    PlatformTransactionManager transactions;

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private long pothole;
    private long garbage;

    @BeforeEach
    void setUp() {
        client.clearMap();
        pothole = client.category("Pothole");
        garbage = client.category("Uncollected");
    }

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    @RepeatedTest(3)
    @DisplayName("many people reporting one new problem at once open one issue, and the rest are asked")
    void simultaneousReportsOpenOneIssue() throws Exception {
        List<Result> results = together(8, () -> client.report(client.citizen(), pothole, LAT, LNG));

        List<Result> created = results.stream().filter(r -> r.status() == 201).toList();
        assertThat(created).as("submissions that opened an issue").hasSize(1);
        assertThat(results).filteredOn(r -> r.status() != 201).hasSize(7).allSatisfy(r -> {
            assertThat(r.status()).isEqualTo(409);
            assertThat(r.candidateIds()).containsExactly(created.getFirst().issueId());
        });
        assertThat(client.openIssues()).isEqualTo(1);
    }

    @Test
    @DisplayName("an unseen issue nearby is a conflict, and nothing is stored")
    void unseenCandidateIsAConflict() {
        long existing = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        long reports = client.reports();

        Result second = client.report(client.citizen(), pothole, LAT, LNG);

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.candidateIds()).containsExactly(existing);
        assertThat(client.reports()).isEqualTo(reports);
        assertThat(client.openIssues()).isEqualTo(1);
    }

    @Test
    @DisplayName("having seen every candidate, the citizen can open a separate issue")
    void seenCandidatesDoNotBlock() {
        long existing = client.report(client.citizen(), pothole, LAT, LNG).issueId();

        Result second = client.reportHavingSeen(client.citizen(), pothole, LAT, LNG, List.of(existing));

        assertThat(second.status()).isEqualTo(201);
        assertThat(second.issueId()).isNotEqualTo(existing);
    }

    @Test
    @DisplayName("one unseen candidate among seen ones is still a conflict, and all are listed")
    void oneUnseenCandidateIsEnough() {
        long seen = client.report(client.citizen(), pothole, LAT, LNG).issueId();
        long unseen = client.reportHavingSeen(client.citizen(), pothole, LAT, LNG, List.of(seen)).issueId();

        Result third = client.reportHavingSeen(client.citizen(), pothole, LAT, LNG, List.of(seen));

        assertThat(third.status()).isEqualTo(409);
        assertThat(third.candidateIds()).containsExactlyInAnyOrder(seen, unseen);
    }

    @Test
    @DisplayName("a second submission at the same place waits until the first transaction ends")
    void sameCategoryWaits() throws Exception {
        try (OpenSubmission first = new OpenSubmission(pothole)) {
            Future<Result> second = pool.submit(() -> client.report(client.citizen(), pothole, LAT, LNG));
            Thread.sleep(Duration.ofSeconds(1));
            assertThat(second.isDone()).as("finished while the first transaction was still open").isFalse();

            first.close();
            assertThat(second.get(10, TimeUnit.SECONDS).status()).isEqualTo(201);
        }
    }

    @Test
    @DisplayName("a second submission a little further on waits too")
    void neighboursWait() throws Exception {
        try (OpenSubmission first = new OpenSubmission(pothole)) {
            // 450 m west, so it stands in another map square.
            Future<Result> second = pool.submit(() -> client.report(client.citizen(), pothole, LAT, LNG - 0.0042));
            Thread.sleep(Duration.ofSeconds(1));
            assertThat(second.isDone()).as("finished while the first transaction was still open").isFalse();

            first.close();
            assertThat(second.get(10, TimeUnit.SECONDS).status()).isEqualTo(201);
        }
    }

    @Test
    @DisplayName("a submission in another part of town does not wait")
    void otherPlaceDoesNotWait() throws Exception {
        try (OpenSubmission first = new OpenSubmission(pothole)) {
            Future<Result> other = pool.submit(() -> client.report(client.citizen(), pothole, LAT + 0.03, LNG));
            assertThat(other.get(10, TimeUnit.SECONDS).status()).isEqualTo(201);
        }
    }

    @Test
    @DisplayName("many people on a line of overlapping squares never block each other for good")
    void overlappingSquaresDoNotDeadlock() throws Exception {
        AtomicInteger next = new AtomicInteger();
        List<Result> results = together(12,
                () -> client.report(client.citizen(), pothole, LAT, LNG + 0.002 * next.getAndIncrement()));
        assertThat(results).allSatisfy(r -> assertThat(r.status()).isEqualTo(201));
    }

    @Test
    @DisplayName("a submission in another category does not wait")
    void otherCategoryDoesNotWait() throws Exception {
        try (OpenSubmission first = new OpenSubmission(pothole)) {
            Future<Result> other = pool.submit(() -> client.report(client.citizen(), garbage, LAT, LNG));
            assertThat(other.get(10, TimeUnit.SECONDS).status()).isEqualTo(201);
        }
    }

    @Test
    @DisplayName("a transaction that rolls back lets the next one through")
    void rollbackReleases() throws Exception {
        new OpenSubmission(pothole).close(); // always rolls back
        assertThat(client.report(client.citizen(), pothole, LAT, LNG).status()).isEqualTo(201);
    }

    /** A transaction that has passed the guard and stays open until closed. It then rolls back. */
    private class OpenSubmission implements AutoCloseable {

        private final CountDownLatch finish = new CountDownLatch(1);
        private final Future<?> done;

        OpenSubmission(long categoryId) throws Exception {
            long citizen = client.citizen();
            CountDownLatch passed = new CountDownLatch(1);
            done = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                tx.setRollbackOnly();
                guard.check(categoryId, Places.of(LAT, LNG), citizen, Set.of());
                passed.countDown();
                try {
                    finish.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(passed.await(10, TimeUnit.SECONDS)).as("guard returned").isTrue();
        }

        @Override
        public void close() throws Exception {
            finish.countDown();
            done.get(10, TimeUnit.SECONDS);
        }
    }

    private <T> List<T> together(int threads, Callable<T> call) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                barrier.await();
                return call.call();
            }));
        }
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(30, TimeUnit.SECONDS));
        }
        return results;
    }
}
