package com.pps.smartenglish.classroom.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Chạy việc phụ (thông báo) sau khi transaction commit. Thông báo ghi bằng transaction riêng và có FK tới users nên nếu gửi lúc
 * transaction ngoài còn giữ khóa dòng users thì tự chờ chính nó (treo trên PostgreSQL).
 */
final class AfterCommit {

    private static final Logger LOG = LoggerFactory.getLogger(AfterCommit.class);

    private AfterCommit() {}

    static void run(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            safe(task);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                safe(task);
            }
        });
    }

    /** Dữ liệu đã commit nên lỗi gửi thông báo chỉ ghi log, không lan thành 500. */
    private static void safe(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            LOG.warn("Post-commit notification failed (data already saved): {}", e.toString(), e);
        }
    }
}
