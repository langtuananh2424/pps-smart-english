package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.shared.config.PostCommitTasks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Chạy việc phụ (thông báo) sau khi transaction commit, trên luồng nền: thông báo ghi bằng transaction riêng, nếu chạy trên luồng
 * request thì vừa giữ vừa xin kết nối DB (bể tự khóa) và vướng khóa dòng users của transaction ngoài.
 */
@Component
final class AfterCommit {

    private static final Logger LOG = LoggerFactory.getLogger(AfterCommit.class);

    // static để các service gọi AfterCommit.run như cũ
    private static volatile PostCommitTasks tasks;

    AfterCommit(PostCommitTasks postCommit) {
        tasks = postCommit;
    }

    static void run(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            submit(task);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                submit(task);
            }
        });
    }

    private static void submit(Runnable task) {
        // tên lớp lambda chứa service gọi, đủ để biết loại thông báo bị mất
        tasks.submit("classroom-notification " + task.getClass().getName(), null, () -> safe(task));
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
