package com.pps.smartenglish.ai.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CircuitBreakerConcurrencyTesterTest {

    @Test
    void onlyOneOfManyCallersProbesAfterTheOpenPeriod() throws Exception {
        var now = new AtomicLong();
        var breaker = new CircuitBreaker(1, Duration.ofSeconds(30), now::get);
        breaker.tryAcquire();
        breaker.record(false);
        now.addAndGet(Duration.ofSeconds(31).toNanos());
        var allowed = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 200; i++) {
                pool.execute(() -> {
                    if (breaker.tryAcquire().isEmpty()) {
                        allowed.incrementAndGet();
                    }
                });
            }
        }
        assertEquals(1, allowed.get());
    }

    /** Lời gọi cũ về muộn, thử lỗi, thử thành công xen kẽ: sau thời gian mở luôn còn đường gọi lại. */
    @Test
    void neverStaysStuckInTheProbeState() throws Exception {
        var now = new AtomicLong();
        var breaker = new CircuitBreaker(3, Duration.ofSeconds(30), now::get);
        try (var pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 5000; i++) {
                pool.execute(() -> {
                    if (breaker.tryAcquire().isEmpty()) {
                        Thread.yield();
                        breaker.record(ThreadLocalRandom.current().nextInt(4) == 0);
                    } else {
                        now.addAndGet(TimeUnit.SECONDS.toNanos(5));
                    }
                });
            }
        }
        now.addAndGet(TimeUnit.SECONDS.toNanos(31));
        assertTrue(breaker.tryAcquire().isEmpty());
    }
}
