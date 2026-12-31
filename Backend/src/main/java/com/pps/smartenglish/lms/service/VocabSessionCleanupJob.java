package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.lms.repository.VocabSessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Đóng phiên luyện từ quá hạn và xóa phiên cũ theo lô (FR-LMS-08). Số lần đúng nằm ở vocab_card_stats nên không mất. */
@Component
public class VocabSessionCleanupJob {

    private static final int BATCH = 500;

    private final VocabSessionRepository sessions;
    private final Clock clock;
    private final boolean enabled;
    private final Duration openFor;
    private final Duration keepFor;

    VocabSessionCleanupJob(VocabSessionRepository sessions, Clock clock,
                           @Value("${app.vocab-practice.cleanup-enabled:true}") boolean enabled,
                           @Value("${app.vocab-practice.open-session-days:7}") int openSessionDays,
                           @Value("${app.vocab-practice.retention-days:30}") int retentionDays) {
        this.sessions = sessions;
        this.clock = clock;
        this.enabled = enabled;
        this.openFor = Duration.ofDays(openSessionDays);
        this.keepFor = Duration.ofDays(retentionDays);
    }

    @Scheduled(fixedDelayString = "${app.vocab-practice.cleanup-poll-ms:3600000}")
    void run() {
        if (enabled) {
            tick();
        }
    }

    /** Mỗi lô một transaction ngắn. Trả số phiên đã xóa. */
    public int tick() {
        Instant now = clock.instant();
        while (sessions.expireOpen(now.minus(openFor), now, BATCH) == BATCH) {
            // còn lô nữa
        }
        int deleted = 0;
        int n;
        do {
            n = sessions.deleteClosed(now.minus(keepFor), BATCH);
            deleted += n;
        } while (n == BATCH);
        return deleted;
    }
}
