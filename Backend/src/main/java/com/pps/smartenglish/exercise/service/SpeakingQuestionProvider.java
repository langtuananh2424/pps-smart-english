package com.pps.smartenglish.exercise.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.config.VideoReflexProperties;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Cấp câu nói cho module ai, kiểm quyền vào bộ câu hỏi bằng BankGate như mọi bài tập khác (bank EXAM cũng qua các policy). */
@Component
class SpeakingQuestionProvider implements SpeakingQuestionSource {

    /** D-43: part 2 tối đa 3 phút, part 1 và 3 tối đa 1 phút. */
    static final int PART2_SECONDS = 180;
    static final int SHORT_PART_SECONDS = 60;

    private final QuestionRepository questions;
    private final QuestionBankRepository banks;
    private final BankGate gate;
    private final VideoReflexProperties reflex;
    private final SpeakingReflexProperties quick;
    private final BankCourses courseOf;
    private final ReflexClipProperties clip;

    SpeakingQuestionProvider(QuestionRepository questions, QuestionBankRepository banks, BankGate gate, VideoReflexProperties reflex,
                             SpeakingReflexProperties quick, BankCourses courseOf, ReflexClipProperties clip) {
        this.clip = clip;
        this.quick = quick;
        this.courseOf = courseOf;
        this.reflex = reflex;
        this.questions = questions;
        this.banks = banks;
        this.gate = gate;
    }

    @Override
    @Transactional(readOnly = true)
    public SpeakingQuestion find(long questionId, long userId, boolean inAssignment, Long attemptId) {
        var q = questions.findById(questionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "question_not_found", "Không tìm thấy câu hỏi"));
        if (!q.getType().isSpeakingLike()) {
            throw ApiException.validation("questionId", "Không phải câu hỏi nói");
        }
        gate.requireFor(q.getBankId(), userId, inAssignment, attemptId != null);
        JsonNode p = q.getPayload();
        boolean video = q.getType().isVideoReflex(q.getVariant());
        boolean writeFirst = SpeakingVariant.VIDEO_SHORT.name().equals(q.getVariant());
        boolean quickSet = q.getType() == QuestionType.SPEAKING_REFLEX; // D-183: bộ phản xạ nói, không có nhánh Viết, mỗi câu tối đa quick.maxRecordings bản ghi
        boolean clipQ = q.getType() == QuestionType.REFLEX_CLIP; // D-248: bước nói của Clip phản xạ, chấm như bộ phản xạ nói
        int part = q.getType() == QuestionType.SPEAKING && q.getVariant() == null ? p.path("part").asInt() : 1; // AFTER_AUDIO, Video phản xạ không có part: chấm như câu ngắn part 1
        int fallback = clipQ ? clip.defaultSeconds() : quickSet ? quick.defaultSeconds()
                : video ? (writeFirst ? reflex.shortSeconds() : reflex.otherSeconds())
                : part == 2 ? PART2_SECONDS : SHORT_PART_SECONDS;
        int max = p.path("maxSeconds").isIntegralNumber() ? p.path("maxSeconds").asInt() : fallback;
        List<String> cue = new ArrayList<>();
        p.path("cueCard").forEach(c -> cue.add(c.asText()));
        return new SpeakingQuestion(q.getId(), part, p.path("prompt").asText(), cue, max,
                banks.findCourseTitle(q.getBankId()).orElse(""), courseOf.of(q.getBankId(), attemptId),
                video ? reflex.maxRecordings() : quickSet ? quick.maxRecordings() : clipQ ? clip.maxRecordings() : 0, writeFirst,
                video ? q.getVariant() : quickSet || clipQ ? q.getType().name() : null); // reflexType: tên biến thể VIDEO_*, giữ chuỗi như trước khi gộp
    }

    @Override
    @Transactional(readOnly = true)
    public SpeakingQuestion findForNewSession(long questionId, long userId, boolean inAssignment, Long attemptId) {
        var q = find(questionId, userId, inAssignment, attemptId);
        var row = questions.findById(questionId).orElseThrow();
        WritingQuestionProvider.requireNotArchived(row);
        courseOf.requireAttemptIfPracticeSet(row.getBankId(), attemptId);
        return q;
    }
}
