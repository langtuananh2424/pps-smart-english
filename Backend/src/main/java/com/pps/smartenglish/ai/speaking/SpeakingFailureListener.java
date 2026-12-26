package com.pps.smartenglish.ai.speaking;

import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.shared.event.AiJobFailed;
import java.time.Clock;
import java.time.Instant;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Job chấm nói lỗi hẳn (đã hoàn lượt) thì lượt nói chuyển FAILED để học viên thấy và thu lại. Chạy trong transaction đánh
 * FAILED job: lỗi ở đây phải ném ra để rollback, nuốt đi thì bài kẹt "đang chấm" mãi.
 */
@Component
class SpeakingFailureListener {

    private final SpeakingSubmissionRepository submissions;
    private final Clock clock;

    SpeakingFailureListener(SpeakingSubmissionRepository submissions, Clock clock) {
        this.submissions = submissions;
        this.clock = clock;
    }

    @EventListener
    void onFailed(AiJobFailed e) {
        if (AiJobKind.SPEAKING_GRADE.name().equals(e.kind())) {
            submissions.failByJob(e.jobId(), Instant.now(clock));
        }
    }
}
