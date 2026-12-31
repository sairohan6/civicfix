package com.civicfix.common.memory;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Memory {

    private final Duration slowerThan;
    /** One thread: however many answers are due, the database gets this work one piece at a time. */
    private final ExecutorService background =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("remembered").factory());

    Memory(@Value("${civicfix.remember.slower-than}") Duration slowerThan) {
        this.slowerThan = slowerThan;
    }

    public <K, V> Remembered<K, V> of(Function<K, V> work) {
        return new Remembered<>(work, slowerThan, System::nanoTime, background);
    }

    @PreDestroy
    void stop() {
        background.shutdownNow();
    }
}
