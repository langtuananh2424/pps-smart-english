package com.pps.smartenglish.support;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dựng tranh chấp tất định: first chạy trong transaction chưa commit, second chạy song song tới khi xong hoặc đứng chờ khóa
 * (xem pg_stat_activity), rồi first mới commit. MockMvc chạy trên luồng gọi nên request trong first nằm trong transaction đó.
 */
public final class LockRace {

    private LockRace() {}

    public static <T> T run(TransactionTemplate tx, JdbcTemplate jdbc, Callable<?> first, Callable<T> second) throws Exception {
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> tx.executeWithoutResult(t -> {
                try {
                    first.call();
                    held.countDown();
                    if (!release.await(20, TimeUnit.SECONDS)) {
                        throw new AssertionError("không được phép commit");
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                } finally {
                    held.countDown();
                }
            }));
            if (!held.await(20, TimeUnit.SECONDS)) {
                throw new AssertionError("first không chạy xong");
            }
            var b = pool.submit(second);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!b.isDone() && jdbc.queryForObject("select count(*) from pg_stat_activity "
                    + "where datname = current_database() and wait_event_type = 'Lock'", Integer.class) == 0) {
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("second không xong cũng không chờ khóa");
                }
                Thread.sleep(20);
            }
            release.countDown();
            a.get(20, TimeUnit.SECONDS);
            return b.get(20, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
