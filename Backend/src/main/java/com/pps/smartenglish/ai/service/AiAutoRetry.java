package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource.SpeakingQuestion;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-147: job chấm Viết/Nói của lượt đã nộp mà lỗi hẳn (hoặc Nói UNCLEAR) được chấm lại tự động đúng một lần. Tái dùng hàng đợi:
 * job quay về PENDING với cờ auto_retried; lần lỗi thứ hai đi đường FAILED cũ (hoàn lượt) và câu tính 0.
 */
@Component
public class AiAutoRetry {

    private static final Set<AiJobKind> KINDS = Set.of(AiJobKind.WRITING_GRADE, AiJobKind.SPEAKING_GRADE, AiJobKind.REWRITE_GRADE);

    private final AttemptLinks attempts;

    AiAutoRetry(AttemptLinks attempts) {
        this.attempts = attempts;
    }

    /** Lượt còn mở thì không: học viên tự làm lại được; chỉ lượt đã nộp mới không còn ai nộp lại. */
    public boolean applies(AiJob job) {
        return job.getAttemptId() != null && job.getRegradeItemId() == null && !job.isAutoRetried()
                && KINDS.contains(job.getKind()) && !isReflexSet(job.getInput()) && !attempts.isOpen(job.getAttemptId());
    }

    /** D-198: câu của bộ phản xạ không chấm lại (im lặng là "không chấm", không phải lỗi); lỗi engine tính 0 cho câu đó. */
    public static boolean isReflexSet(com.fasterxml.jackson.databind.JsonNode input) {
        return input != null && SpeakingQuestion.isBatchGraded(input.path("reflexType").asText()); // D-247: Clip phản xạ cũng vậy
    }
}
