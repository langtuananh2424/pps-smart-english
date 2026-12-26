package com.pps.smartenglish.shared.config;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Việc phụ sau commit (XP, streak, huy hiệu, thông báo). Chạy ngoài luồng request vì listener sau commit còn giữ kết nối DB,
 * xin thêm kết nối ở đó thì bể tự khóa. Việc không chạy được luôn ghi ERROR để bù tay.
 */
@Component
public class PostCommitTasks implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(PostCommitTasks.class);

    private final int threads;
    private final int capacity;
    private final Duration shutdownWait;
    private final Duration readWait;
    private final Map<Long, CompletableFuture<Void>> byUser = new ConcurrentHashMap<>();
    private volatile BoundedTasks tasks;

    PostCommitTasks(@Value("${app.post-commit.threads:4}") int threads,
                    @Value("${app.post-commit.queue-capacity:10000}") int capacity,
                    @Value("${app.post-commit.shutdown-wait:30s}") Duration shutdownWait,
                    @Value("${app.post-commit.read-wait:2s}") Duration readWait) {
        this.threads = threads;
        this.capacity = capacity;
        this.shutdownWait = shutdownWait;
        this.readWait = readWait;
        this.tasks = new BoundedTasks("post-commit-", threads, capacity);
    }

    /** what: loại việc và id, chỉ dùng để ghi log. userId null khi việc không cần chờ đọc lại. */
    public void submit(String what, Long userId, Runnable work) {
        var done = new CompletableFuture<Void>();
        if (userId != null) {
            byUser.merge(userId, done, (a, b) -> CompletableFuture.allOf(a, b));
        }
        try {
            tasks.execute(new Task(what, () -> {
                try {
                    work.run();
                } catch (RuntimeException e) {
                    log.error("Post-commit task failed: {} ({})", what, e.getClass().getSimpleName());
                } finally {
                    finish(userId, done);
                }
            }));
        } catch (RejectedExecutionException e) {
            log.error("Post-commit task dropped, queue full or shutting down: {}", what);
            finish(userId, done);
        }
    }

    /** Màn kết quả đọc XP ngay sau khi nộp: chờ có hạn việc đang dở của người này. Gọi khi không giữ transaction. */
    public void awaitUser(long userId) {
        var pending = byUser.get(userId);
        if (pending == null) {
            return;
        }
        try {
            pending.get(readWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            log.warn("Post-commit tasks still running for user {}", userId);
        }
    }

    public boolean awaitIdle(Duration max) {
        return tasks.awaitIdle(max);
    }

    private void finish(Long userId, CompletableFuture<Void> done) {
        done.complete(null);
        if (userId != null) {
            byUser.computeIfPresent(userId, (k, v) -> v.isDone() ? null : v);
        }
    }

    @Override
    public void start() {
        if (tasks.isClosed()) {
            tasks = new BoundedTasks("post-commit-", threads, capacity);
        }
    }

    @Override
    public void stop() {
        tasks.close(shutdownWait).forEach(t -> log.error("Post-commit task not run before shutdown: {}", t));
    }

    @Override
    public boolean isRunning() {
        return !tasks.isClosed();
    }

    /** Thấp hơn pha của web server nên dừng sau khi request cuối đã xong, và trước khi bể kết nối bị hủy. */
    @Override
    public int getPhase() {
        return 0;
    }

    private record Task(String what, Runnable body) implements Runnable {
        @Override
        public void run() {
            body.run();
        }

        @Override
        public String toString() {
            return what;
        }
    }
}
