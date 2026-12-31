package com.civicfix;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.ReportTestClient.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Moves an issue through its life by the real API. */
@TestComponent
public class IssueJourney {

    private final ReportTestClient client;
    private final JdbcClient jdbc;

    IssueJourney(ReportTestClient client, JdbcClient jdbc) {
        this.client = client;
        this.jdbc = jdbc;
    }

    public Result review(long admin, long issue, int severity) {
        return client.post(admin, "/api/v1/issues/" + issue + "/review",
                "{\"version\":" + version(issue) + ",\"severity\":" + severity + ",\"approvedPhotoIds\":[]}");
    }

    public Result assign(long admin, long issue, long worker) {
        return client.post(admin, "/api/v1/issues/" + issue + "/assign",
                "{\"version\":" + version(issue) + ",\"workerId\":" + worker + "}");
    }

    public Result merge(long admin, long issue, long target) {
        return client.post(admin, "/api/v1/issues/" + issue + "/merge",
                "{\"version\":" + version(issue) + ",\"targetIssueId\":" + target + "}");
    }

    public Result start(long worker, long issue) {
        return client.post(worker, "/api/v1/issues/" + issue + "/start", "{\"version\":" + version(issue) + "}");
    }

    public Result resolve(long worker, long issue, Object... moreFields) {
        List<Object> fields = new ArrayList<>(List.of("version", version(issue)));
        fields.addAll(List.of(moreFields));
        return client.form(worker, "/api/v1/issues/" + issue + "/resolve", 2, fields.toArray());
    }

    public Result confirm(long person, long issue) {
        return client.form(person, "/api/v1/issues/" + issue + "/verification", 0,
                "round", round(issue), "confirmed", true);
    }

    public Result dispute(long person, long issue) {
        return client.form(person, "/api/v1/issues/" + issue + "/verification", 1,
                "round", round(issue), "confirmed", false);
    }

    /** From a new or reopened issue to one that waits for its reporters. */
    public void repair(long admin, long worker, long issue) {
        review(admin, issue, 2);
        assign(admin, issue, worker);
        start(worker, issue);
        assertThat(resolve(worker, issue).status()).isEqualTo(204);
    }

    public long version(long issue) {
        return jdbc.sql("select version from civic_issue where id = ?").param(issue).query(Long.class).single();
    }

    private int round(long issue) {
        return jdbc.sql("select resolution_round from civic_issue where id = ?").param(issue)
                .query(Integer.class).single();
    }

    /** Starts all of them at the same moment and returns their answers in order. */
    @SafeVarargs
    public static <T> List<T> together(Callable<T>... actions) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(actions.length)) {
            var running = Stream.of(actions).map(a -> pool.submit(() -> {
                start.await();
                return a.call();
            })).toList();
            start.countDown();
            List<T> answers = new ArrayList<>();
            for (var one : running) {
                answers.add(one.get());
            }
            return answers;
        }
    }
}
