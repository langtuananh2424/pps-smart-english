package com.pps.smartenglish.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.commerce.service.OrderExpiryJob;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Job nền chạy giữa lúc đo không được lẫn vào số câu SQL của luồng test. */
@TestPropertySource(properties = ThreadSqlCounter.PROPERTY)
class ThreadSqlCounterTest extends ApiTestBase {

    @Autowired OrderExpiryJob job;

    @Test
    void ignoresStatementsOfBackgroundJobs() throws Exception {
        ThreadSqlCounter.reset();
        job.expire();
        long own = ThreadSqlCounter.count();

        CompletableFuture.runAsync(job::expire).get(10, TimeUnit.SECONDS);

        assertEquals(1, own);
        assertEquals(own, ThreadSqlCounter.count());
    }
}
