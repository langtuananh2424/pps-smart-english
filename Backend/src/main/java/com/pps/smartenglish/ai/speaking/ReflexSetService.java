package com.pps.smartenglish.ai.speaking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.service.AiJobService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-198 (FR-AI-03, FR-AI-04): khi nộp lượt của bộ phản xạ nói, có ít nhất một câu đã trả lời thì trừ 1 lượt (trọng số REFLEX_SET) và
 * tạo job chấm cả bộ; không trả lời câu nào thì không tạo job, không trừ. Hết lượt lúc nộp (tiêu ở nơi khác giữa chừng) thì vẫn nộp
 * được: job không trừ và không gọi Cam. Bài giáo viên giao không trừ lượt (D-130).
 */
@Service
public class ReflexSetService {

    private final SpeakingSubmissionRepository submissions;
    private final AiJobService aiJobs;
    private final ObjectMapper mapper;
    private final Clock clock;

    ReflexSetService(SpeakingSubmissionRepository submissions, AiJobService aiJobs, ObjectMapper mapper, Clock clock) {
        this.clock = clock;
        this.submissions = submissions;
        this.aiJobs = aiJobs;
        this.mapper = mapper;
    }

    /** Gọi trong transaction nộp lượt (đã khóa dòng lượt) để rollback kéo theo cả lượt đã trừ. Trả id job chấm bộ nếu có. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Long> enqueueOnSubmit(long userId, long attemptId, Long courseId, boolean assigned) {
        boolean answered = submissions.findByAttemptIdOrderByIdAsc(attemptId).stream()
                .anyMatch(s -> !SpeakingSubmission.ABANDONED.contains(s.getStatus()));
        if (!answered) {
            return Optional.empty();
        }
        String queuedAt = Instant.now(clock).toString(); // mốc chờ tính bằng Clock của ứng dụng (created_at do Hibernate ghi bằng giờ hệ thống)
        var withMeaning = mapper.createObjectNode().put("meaning", true).put("queuedAt", queuedAt);
        if (assigned) {
            return Optional.of(aiJobs.enqueueUncharged(userId, AiJobKind.REFLEX_SET_GRADE, withMeaning, attemptId));
        }
        var charged = aiJobs.enqueueCharged(userId, AiJobKind.REFLEX_SET_GRADE, withMeaning, null, attemptId, AiTask.REFLEX_SET, courseId);
        if (charged.isPresent()) {
            return charged;
        }
        return Optional.of(aiJobs.enqueueUncharged(userId, AiJobKind.REFLEX_SET_GRADE, mapper.createObjectNode().put("meaning", false).put("queuedAt", queuedAt), attemptId));
    }
}
