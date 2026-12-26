package com.pps.smartenglish.shared.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PostCommitTasksTest {

    private final PostCommitTasks tasks = new PostCommitTasks(1, 1, Duration.ofSeconds(5), Duration.ofSeconds(5));

    /** Hàng đầy thì bỏ (không chạy trên luồng người gọi); awaitUser và stop đều chờ việc đã nhận chạy xong. */
    @Test
    void fullQueueDropsWithoutRunningOnCallerAndShutdownDrains() throws Exception {
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        List<String> ran = new ArrayList<>();
        tasks.submit("first", 1L, () -> {
            started.countDown();
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            ran.add("first");
        });
        assertTrue(started.await(5, TimeUnit.SECONDS));
        tasks.submit("queued", 1L, () -> ran.add("queued"));
        tasks.submit("dropped", 1L, () -> ran.add("dropped"));
        assertEquals(List.of(), ran);

        release.countDown();
        tasks.awaitUser(1L);
        assertEquals(List.of("first", "queued"), ran);

        tasks.submit("last", null, () -> ran.add("last"));
        tasks.stop();
        assertEquals(List.of("first", "queued", "last"), ran);
    }
}
