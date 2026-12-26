package com.pps.smartenglish.ai.worker;

import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.shared.event.AttemptGradingSettled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Báo cho API (mọi instance) biết job vừa xong qua Redis Pub/Sub, sau khi transaction đã commit. Mất tin hoặc Redis chết
 * không làm hỏng job: luồng SSE tự đọc lại DB theo nhịp keep-alive.
 * shortcut: worker poll DB mỗi 1 s thay vì LISTEN/NOTIFY của PostgreSQL; chuyển sang NOTIFY khi job > ~200/s.
 */
@Component
public class ResultNotifier {

    public static final String CHANNEL_PREFIX = "ai:result:";
    private static final Logger log = LoggerFactory.getLogger(ResultNotifier.class);

    private final StringRedisTemplate redis;
    private final ApplicationEventPublisher events;

    ResultNotifier(StringRedisTemplate redis, ApplicationEventPublisher events) {
        this.redis = redis;
        this.events = events;
    }

    /** Job vừa FAILED (đã commit): đẩy kết quả và báo lượt làm bài chốt xong để người học được thông báo. */
    void failed(AiJob job) {
        publish(job.getId());
        if (job.getAttemptId() != null && job.getRegradeItemId() == null) {
            events.publishEvent(new AttemptGradingSettled(job.getAttemptId(), job.getUserId()));
        }
    }

    void publish(long jobId) {
        try {
            redis.convertAndSend(CHANNEL_PREFIX + jobId, "done");
        } catch (RuntimeException e) {
            log.warn("Cannot publish the result of job {} to Redis: {}", jobId, e.toString());
        }
    }
}
