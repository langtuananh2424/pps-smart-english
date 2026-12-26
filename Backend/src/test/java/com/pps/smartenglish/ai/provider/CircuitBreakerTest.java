package com.pps.smartenglish.ai.provider;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CircuitBreakerTest {

    @Test
    void opensAfterThresholdThenAllowsExactlyOneProbe() {
        var now = new AtomicLong();
        var b = new CircuitBreaker(5, Duration.ofSeconds(30), now::get);
        for (int i = 0; i < 4; i++) {
            b.record(false);
        }
        b.record(true); // lỗi phải liên tiếp
        for (int i = 0; i < 5; i++) {
            assertTrue(b.tryAcquire().isEmpty());
            b.record(false);
        }
        assertFalse(b.tryAcquire().isEmpty());
        now.addAndGet(Duration.ofSeconds(31).toNanos());
        assertTrue(b.tryAcquire().isEmpty(), "lời gọi thử");
        assertFalse(b.tryAcquire().isEmpty(), "chỉ một lời gọi thử");
        b.record(false);
        assertFalse(b.tryAcquire().isEmpty(), "thử hỏng thì mở lại");
        now.addAndGet(Duration.ofSeconds(31).toNanos());
        assertTrue(b.tryAcquire().isEmpty());
        b.record(true);
        assertTrue(b.tryAcquire().isEmpty());
        assertTrue(b.tryAcquire().isEmpty());
    }
}
