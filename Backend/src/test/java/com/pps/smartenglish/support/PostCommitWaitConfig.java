package com.pps.smartenglish.support;

import com.pps.smartenglish.shared.config.PostCommitTasks;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** XP, thông báo và thư chạy nền: sau mỗi request chờ (có hạn) cho xong để test kiểm ngay được. */
@TestConfiguration
public class PostCommitWaitConfig {

    private static final Duration MAX = Duration.ofSeconds(10);

    @Bean
    MockMvcBuilderCustomizer waitForBackgroundWork(PostCommitTasks tasks,
                                                   @Qualifier("applicationTaskExecutor") ThreadPoolTaskExecutor async) {
        return builder -> builder.alwaysDo(result -> {
            var pool = async.getThreadPoolExecutor();
            long deadline = System.nanoTime() + MAX.toNanos();
            // số đếm của pool chỉ gần đúng, nên phải thấy rảnh hai lần liên tiếp
            for (int idle = 0; idle < 2 && System.nanoTime() < deadline; ) {
                idle = pool.getCompletedTaskCount() < pool.getTaskCount() ? 0 : idle + 1;
                LockSupport.parkNanos(idle == 0 ? 2_000_000 : 100_000);
            }
            tasks.awaitIdle(MAX);
        });
    }
}
