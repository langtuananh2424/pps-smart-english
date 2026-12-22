package com.pps.smartenglish.exercise.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.reflexclip.ReflexClipQuestionSource;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** D-248: cấp câu Clip phản xạ của bộ trong lượt cho module ai; quyền vào lượt do nơi gọi kiểm (AttemptLinks). */
@Component
class ReflexClipQuestionProvider implements ReflexClipQuestionSource {

    private final StudentAttemptRepository attempts;
    private final QuestionRepository questions;
    private final ReflexClipProperties props;

    ReflexClipQuestionProvider(StudentAttemptRepository attempts, QuestionRepository questions, ReflexClipProperties props) {
        this.attempts = attempts;
        this.questions = questions;
        this.props = props;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClipQuestion> questions(long attemptId) {
        return attempts.findById(attemptId).map(a -> questions.findActiveByBankId(a.getBankId()).stream()
                .filter(q -> q.getType() == QuestionType.REFLEX_CLIP && q.getPayload() != null)
                .map(q -> {
                    JsonNode p = q.getPayload();
                    return new ClipQuestion(q.getId(), p.path("prompt").asText(), textOrNull(p, "sampleAnswer"), textOrNull(p, "hint"),
                            p.path("at").asDouble(), p.path("maxSeconds").isIntegralNumber() ? p.path("maxSeconds").asInt() : props.defaultSeconds());
                })
                .sorted(Comparator.comparingDouble(ClipQuestion::at).thenComparingLong(ClipQuestion::id))
                .toList()).orElse(List.of());
    }

    private static String textOrNull(JsonNode p, String name) {
        String t = p.path(name).asText("");
        return t.isBlank() ? null : t;
    }
}
