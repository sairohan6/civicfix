package com.civicfix.common.memory;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Keeps answers that are expensive to work out, for as long as they are expensive: twenty times as long as
 * the work took, and never longer than a minute. So the work takes at most a twentieth of the time, and an
 * answer that is quick to get is not kept at all. A small CivicFix always shows the numbers of this moment.
 *
 * <p>When an answer is due again, one caller starts the work in the background, and everyone gets the old
 * answer meanwhile. Each copy of the server remembers for itself, which is fine for numbers to look at.
 * Never use it to decide something.
 */
public final class Remembered<K, V> {

    private static final int TIMES_THE_WORK = 20;
    private static final Duration LONGEST = Duration.ofMinutes(1);

    /** If nobody asked for this long, the old answer is not good enough even for a moment. */
    private static final Duration TOO_OLD = Duration.ofMinutes(5);

    private record Answer<V>(V value, long at, long keepFor) {}

    private final Function<K, V> work;
    private final long slowerThan;
    private final LongSupplier nanoTime;
    private final Executor background;
    private final Map<K, Answer<V>> answers = new ConcurrentHashMap<>();
    private final Map<K, CompletableFuture<V>> running = new ConcurrentHashMap<>();

    Remembered(Function<K, V> work, Duration slowerThan, LongSupplier nanoTime, Executor background) {
        this.work = work;
        this.slowerThan = slowerThan.toNanos();
        this.nanoTime = nanoTime;
        this.background = background;
    }

    public V get(K key) {
        Answer<V> known = answers.get(key);
        long age = known == null ? Long.MAX_VALUE : nanoTime.getAsLong() - known.at();
        if (age > TOO_OLD.toNanos()) {
            return workOut(key);
        }
        if (age > known.keepFor() && !running.containsKey(key)) {
            background.execute(() -> workOut(key));
        }
        return known.value();
    }

    /** If ten people ask at once, one does the work and the others wait for it. */
    private V workOut(K key) {
        CompletableFuture<V> mine = new CompletableFuture<>();
        CompletableFuture<V> earlier = running.putIfAbsent(key, mine);
        if (earlier != null) {
            try {
                return earlier.join();
            } catch (CompletionException e) {
                throw e.getCause() instanceof RuntimeException cause ? cause : e;
            }
        }
        try {
            long start = nanoTime.getAsLong();
            V value = work.apply(key);
            long now = nanoTime.getAsLong();
            if (now - start < slowerThan) {
                answers.remove(key);
            } else {
                answers.put(key, new Answer<>(value, now, Math.min((now - start) * TIMES_THE_WORK, LONGEST.toNanos())));
            }
            mine.complete(value);
            return value;
        } catch (RuntimeException | Error e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            running.remove(key, mine);
        }
    }
}
