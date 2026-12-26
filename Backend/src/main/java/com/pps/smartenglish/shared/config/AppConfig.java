package com.pps.smartenglish.shared.config;

import java.time.Clock;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.LoggerFactory;
import org.springframework.boot.task.ThreadPoolTaskExecutorCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableAsync
@EnableScheduling
public class AppConfig {

    /** Hàng @Async đầy: ghi ERROR thay vì ném ra request đã commit. */
    @Bean
    ThreadPoolTaskExecutorCustomizer logRejectedAsync() {
        return executor -> executor.setRejectedExecutionHandler((task, pool) -> {
            if (pool.isShutdown()) {
                throw new RejectedExecutionException("async executor is shut down");
            }
            LoggerFactory.getLogger(AppConfig.class).error("Async task dropped, queue full (email not sent)");
        });
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
