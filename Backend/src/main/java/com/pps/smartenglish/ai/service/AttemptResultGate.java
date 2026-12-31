package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.repository.WritingSessionRepository;
import com.pps.smartenglish.ai.speaking.SpeakingSubmissionRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import org.springframework.stereotype.Component;

/**
 * D-147: điểm và bản sửa của phiên Viết/Nói gắn lượt chỉ lộ khi lượt đã nộp và mọi job chấm của lượt đã xong. Trước đó
 * học viên đọc bản sửa rồi mở phiên mới dán vào để nâng điểm.
 */
@Component
public class AttemptResultGate {

    private final AttemptLinks attempts;
    private final AiJobRepository jobs;
    private final WritingSessionRepository writing;
    private final SpeakingSubmissionRepository speaking;

    AttemptResultGate(AttemptLinks attempts, AiJobRepository jobs, WritingSessionRepository writing, SpeakingSubmissionRepository speaking) {
        this.attempts = attempts;
        this.jobs = jobs;
        this.writing = writing;
        this.speaking = speaking;
    }

    /** true = phải giấu điểm. attemptId null (phiên luyện tập) thì không giấu. */
    public boolean sealed(Long attemptId) {
        return attemptId != null && !sealedAttempts(List.of(attemptId)).isEmpty();
    }

    /**
     * Phiên của học viên userId trên câu questionId. Gắn lượt thì theo lượt; luyện riêng (không gắn) mà câu đang nằm trong một
     * lượt chưa nộp của chính học viên thì cũng giấu (phiên tạo trước khi mở lượt).
     */
    public boolean sealedSession(long userId, long questionId, Long attemptId) {
        return sessionSeals(userId, List.of(questionId), attemptId == null ? List.of() : List.of(attemptId)).test(questionId, attemptId);
    }

    /**
     * Bản gộp của sealedSession cho danh sách phiên: hỏi trước một lần, trả hàm (questionId, attemptId) -> phải giấu. Kết quả phụ
     * thuộc cả câu lẫn lượt, không được nhớ theo riêng lượt.
     */
    public BiPredicate<Long, Long> sessionSeals(long userId, Collection<Long> questionIds, Collection<Long> attemptIds) {
        var sealedIds = sealedAttempts(attemptIds.stream().filter(Objects::nonNull).distinct().toList());
        // D-152: câu có thể nằm đồng thời trong lượt Luyện thêm và lượt của bộ; còn lượt nào mở thì kết quả của lượt kia vẫn giấu
        var openQuestions = attempts.questionsInOpenAttempts(userId, questionIds.stream().distinct().toList());
        return (question, attempt) -> (attempt != null && sealedIds.contains(attempt)) || openQuestions.contains(question);
    }

    /** Lượt còn mở hoặc còn job chấm chưa xong. */
    private Set<Long> sealedAttempts(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> out = new HashSet<>(attempts.openAmong(ids));
        out.addAll(jobs.findAttemptIdsWithPending(ids));
        return out;
    }

    /** Job chấm Viết/Nói: theo lượt của job, hoặc theo câu của phiên khi job không gắn lượt. Job chấm lại của Admin không giấu. */
    public boolean sealed(AiJob job) {
        if (job.getAttemptId() != null && sealed(job.getAttemptId())) {
            return true;
        }
        Long question = switch (job.getKind()) {
            case WRITING_GRADE -> job.getSessionId() == null ? null : writing.findById(job.getSessionId()).map(s -> s.getQuestionId()).orElse(null);
            case SPEAKING_GRADE -> speaking.findByJobId(job.getId()).map(s -> s.getQuestionId()).orElse(null);
            default -> null;
        };
        return question != null && attempts.openAttemptForQuestion(job.getUserId(), question) != null;
    }
}
