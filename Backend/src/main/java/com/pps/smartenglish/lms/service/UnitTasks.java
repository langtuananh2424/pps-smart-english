package com.pps.smartenglish.lms.service;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Ghi unit mở chạy ngoài luồng request: listener sau commit chạy khi request còn giữ kết nối, lấy thêm kết nối ở đó thì cạn bể.
 * Không khai là bean Executor để không làm Spring Boot bỏ executor mặc định của @Async. Hàng đầy thì bỏ: lần đọc sau tự ghi bù.
 */
@Component
class UnitTasks {

    private static final Logger log = LoggerFactory.getLogger(UnitTasks.class);

    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(2, 2, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1000), Thread.ofPlatform().name("unit-", 0).daemon().factory());

    void submit(Runnable task) {
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log.warn("Recording opened units failed, skipped: {}", e.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("Recording opened units skipped: queue full or shutting down");
        }
    }

    @PreDestroy
    void close() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
            executor.shutdownNow();
        }
    }
}
