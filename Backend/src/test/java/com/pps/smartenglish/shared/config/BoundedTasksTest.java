package com.pps.smartenglish.shared.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class BoundedTasksTest {

    private static final Duration MAX = Duration.ofSeconds(10);

    /** Việc vừa rời hàng đợi mà luồng chưa kịp chạy vẫn phải được tính là đang dở. */
    @Test
    void awaitIdleNeverReturnsBeforeSubmittedWorkIsDone() {
        var tasks = new BoundedTasks("await-", 4, 100);
        var done = new AtomicInteger();
        for (int i = 1; i <= 10_000; i++) {
            tasks.execute(done::incrementAndGet);
            assertTrue(tasks.awaitIdle(MAX));
            assertEquals(i, done.get());
        }
        tasks.close(MAX);
    }

    @Test
    void failedAndRejectedWorkDoesNotBlockIdle() throws Exception {
        var tasks = new BoundedTasks("await-", 1, 1);
        var release = new CountDownLatch(1);
        tasks.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        tasks.execute(() -> {
            throw new IllegalStateException("expected by test");
        });
        assertThrows(RejectedExecutionException.class, () -> tasks.execute(() -> {}));
        release.countDown();
        assertTrue(tasks.awaitIdle(MAX));
        tasks.close(MAX);
    }
}
