package com.civicfix.common.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RememberedTest {

    private final AtomicLong time = new AtomicLong();
    private final AtomicInteger runs = new AtomicInteger();
    private final Queue<Runnable> background = new ArrayDeque<>();
    private Duration cost = Duration.ofSeconds(1);

    private final Remembered<String, Integer> numbers = new Remembered<>(key -> {
        time.addAndGet(cost.toNanos());
        return runs.incrementAndGet();
    }, Duration.ofMillis(100), time::get, background::add);

    private void wait(Duration duration) {
        time.addAndGet(duration.toNanos());
    }

    @Test
    void aQuickAnswerIsNeverKept() {
        cost = Duration.ofMillis(99);
        assertThat(numbers.get("a")).isEqualTo(1);
        assertThat(numbers.get("a")).isEqualTo(2);
    }

    @Test
    void aSlowAnswerIsKeptTwentyTimesAsLongAsItTook() {
        assertThat(numbers.get("a")).isEqualTo(1);
        wait(Duration.ofSeconds(20));
        assertThat(numbers.get("a")).isEqualTo(1);
        assertThat(background).isEmpty();
        assertThat(numbers.get("another")).isEqualTo(2);
    }

    @Test
    void whenItIsDueTheOldAnswerStaysUntilTheNewOneIsReady() {
        numbers.get("a");
        wait(Duration.ofSeconds(21));
        assertThat(numbers.get("a")).isEqualTo(1);
        assertThat(background).hasSize(1);
        background.remove().run();
        assertThat(numbers.get("a")).isEqualTo(2);
    }

    @Test
    void nothingIsKeptLongerThanAMinute() {
        cost = Duration.ofMinutes(1);
        numbers.get("a");
        wait(Duration.ofSeconds(61));
        numbers.get("a");
        assertThat(background).hasSize(1);
    }

    @Test
    void aVeryOldAnswerIsNotShownAtAll() {
        numbers.get("a");
        wait(Duration.ofMinutes(6));
        assertThat(numbers.get("a")).isEqualTo(2);
    }

    @Test
    void peopleWhoAskTogetherShareTheWork() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        Remembered<String, Integer> slow = new Remembered<>(key -> {
            started.countDown();
            await(go);
            return runs.incrementAndGet();
        }, Duration.ZERO, System::nanoTime, Runnable::run);
        try (var people = Executors.newFixedThreadPool(8)) {
            List<Future<Integer>> answers = IntStream.range(0, 8).mapToObj(i -> people.submit(() -> slow.get("a"))).toList();
            await(started);
            go.countDown();
            for (Future<Integer> answer : answers) {
                assertThat(answer.get()).isEqualTo(1);
            }
        }
        assertThat(runs).hasValue(1);
    }

    @Test
    void aFailureIsNotRemembered() {
        Remembered<String, Integer> failing = new Remembered<>(key -> {
            if (runs.incrementAndGet() == 1) {
                throw new IllegalStateException("no database");
            }
            return 7;
        }, Duration.ZERO, time::get, Runnable::run);
        assertThatThrownBy(() -> failing.get("a")).hasMessage("no database");
        assertThat(failing.get("a")).isEqualTo(7);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
