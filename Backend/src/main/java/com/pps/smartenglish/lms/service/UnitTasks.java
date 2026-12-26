package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.shared.config.BoundedTasks;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Ghi unit mở chạy ngoài luồng request: listener sau commit chạy khi request còn giữ kết nối, lấy thêm kết nối ở đó thì cạn bể.
 * Hàng đầy thì bỏ: lần đọc sau tự ghi bù.
 */
@Component
class UnitTasks {

    private static final Logger log = LoggerFactory.getLogger(UnitTasks.class);

    private final BoundedTasks tasks = new BoundedTasks("unit-", 2, 1000);

    void submit(Runnable task) {
        try {
            tasks.execute(() -> {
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
    void close() {
        tasks.close(Duration.ofSeconds(5));
    }
}
