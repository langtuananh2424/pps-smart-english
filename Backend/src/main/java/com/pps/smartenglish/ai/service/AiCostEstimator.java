package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource;
import com.pps.smartenglish.shared.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * HV-AI-02: báo trước một lần chấm Viết/Nói trừ bao nhiêu lượt và người học còn bao nhiêu, theo đúng luật trừ của
 * WritingService/SpeakingService: bài giao không trừ (D-130), bộ phản xạ trừ một lần lúc nộp lượt (D-198).
 */
@Service
public class AiCostEstimator {

    /** free: lần chấm này không trừ lượt; perSet: chỉ trừ một lần cho cả bộ lúc nộp. */
    public record Estimate(String task, int cost, int available, boolean free, boolean perSet) {}

    private final WritingQuestionSource writing;
    private final SpeakingQuestionSource speaking;
    private final AttemptLinks attemptLinks;
    private final AiTaskWeights weights;
    private final AiQuotaService quota;

    AiCostEstimator(WritingQuestionSource writing, SpeakingQuestionSource speaking, AttemptLinks attemptLinks,
                    AiTaskWeights weights, AiQuotaService quota) {
        this.writing = writing;
        this.speaking = speaking;
        this.attemptLinks = attemptLinks;
        this.weights = weights;
        this.quota = quota;
    }

    @Transactional(readOnly = true)
    public Estimate estimate(long userId, String kind, long questionId, Long attemptId, Long assignmentId) {
        boolean inAssignment = assignmentId != null;
        if (attemptId != null) {
            attemptLinks.requireOpen(userId, attemptId, questionId); // không cho dò lượt của người khác
        }
        AiTask task;
        Long courseId;
        boolean perSet = false;
        // find() kiểm quyền vào bộ câu hỏi như lúc mở phiên thật.
        if ("WRITING".equals(kind)) {
            var q = writing.find(questionId, userId, inAssignment, attemptId);
            task = q.aiTask();
            courseId = q.courseId();
        } else if ("SPEAKING".equals(kind)) {
            var q = speaking.find(questionId, userId, inAssignment, attemptId);
            perSet = q.isReflexSet();
            task = q.isReflexClip() ? AiTask.REFLEX_CLIP_SPEAK : perSet ? AiTask.REFLEX_SET : AiTask.SPEAKING_PART;
            courseId = q.courseId();
        } else {
            throw ApiException.validation("kind", "Chỉ nhận WRITING hoặc SPEAKING");
        }
        boolean free = inAssignment || attemptLinks.isAssigned(attemptId);
        return new Estimate(task.name(), weights.of(task), quota.available(userId, courseId), free, perSet);
    }
}
