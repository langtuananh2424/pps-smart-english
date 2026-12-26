package com.pps.smartenglish.shared.config;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

/** Luồng nền có hàng đợi có trần. Không khai là bean Executor để không làm Spring Boot bỏ executor mặc định của @Async. */
public final class BoundedTasks {

    private final ThreadPoolExecutor executor;
    /** Việc đã giao mà chưa xong. getTaskCount() chỉ gần đúng: bỏ sót việc vừa rời hàng đợi mà luồng chưa kịp chạy. */
    private final AtomicLong unfinished = new AtomicLong();

    public BoundedTasks(String name, int threads, int capacity) {
        executor = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(capacity),
                Thread.ofPlatform().name(name, 0).daemon().factory()) {
            @Override
            protected void afterExecute(Runnable task, Throwable failure) {
                unfinished.decrementAndGet();
            }
        };
    }

    /** Ném RejectedExecutionException khi hàng đầy hoặc đang tắt; không bao giờ chạy trên luồng người gọi. */
    public void execute(Runnable task) {
        unfinished.incrementAndGet();
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            unfinished.decrementAndGet();
            throw e;
        }
    }

    public boolean isClosed() {
        return executor.isShutdown();
    }

    /** Chờ có hạn đến khi mọi việc đã giao chạy xong. */
    public boolean awaitIdle(Duration max) {
        long deadline = System.nanoTime() + max.toNanos();
        while (unfinished.get() > 0) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            LockSupport.parkNanos(2_000_000);
        }
        return true;
    }

    /** Ngừng nhận việc, chờ hàng cạn; trả các việc chưa kịp chạy. */
    public List<Runnable> close(Duration max) {
        executor.shutdown();
        try {
            if (executor.awaitTermination(max.toMillis(), TimeUnit.MILLISECONDS)) {
                return List.of();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return executor.shutdownNow();
    }
}
