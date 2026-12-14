package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TrueFalseVariant;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Key và câu trả lời đều dùng {value}; biến thể xác định bộ giá trị hợp lệ. */
@Component
class TrueFalseGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.TRUE_FALSE;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        TrueFalseVariant variant = TrueFalseVariant.fromCode(input.variant());
        String wanted = input.answerKey() == null ? null : JsonValues.normalized(input.answerKey().path("value"));
        String given = JsonValues.normalized(answer.path("value"));
        return variant != null && wanted != null && wanted.equals(given)
                && variant.options().contains(given.toUpperCase(Locale.ROOT));
    }
}
