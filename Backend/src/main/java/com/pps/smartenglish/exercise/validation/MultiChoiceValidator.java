package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Chọn nhiều đáp án: payload tùy chọn {scoring, pick}; pick chỉ là hướng dẫn hiển thị.
 * Cần ít nhất một lựa chọn đúng và ít nhất một lựa chọn sai.
 */
@Component
class MultiChoiceValidator implements QuestionValidator {

    @Override
    public QuestionType type() {
        return QuestionType.CHOICE_MANY;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        if (QuestionValidators.normalize(d.payload()) != null) {
            JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("scoring", "pick"));
            JsonRules.scoring(payload);
            if (payload.has("pick")) {
                int pick = JsonRules.integer(payload, "pick", "payload");
                if (pick < 2 || pick > d.choices().size()) {
                    throw JsonRules.bad("payload.pick", "import_pick_range");
                }
            }
        }
        JsonRules.requireNone(QuestionValidators.normalize(d.answerKey()), "answerKey", "question_key_in_choices");
        long correct = McqValidator.countCorrect(d.choices());
        if (correct < 1 || correct >= d.choices().size()) {
            throw JsonRules.bad("choices", "question_correct_and_wrong");
        }
    }
}
