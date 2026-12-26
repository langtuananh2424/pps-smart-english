package com.pps.smartenglish.exercise.validation;

import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Trắc nghiệm một đáp án: đáp án nằm ở choices (is_correct). */
@Component
class McqValidator implements QuestionValidator {

    @Override
    public QuestionType type() {
        return QuestionType.CHOICE_ONE;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonRules.requireNone(QuestionValidators.normalize(d.payload()), "payload", "question_mcq_no_payload");
        JsonRules.requireNone(QuestionValidators.normalize(d.answerKey()), "answerKey", "question_mcq_key_in_choices");
        if (countCorrect(d.choices()) != 1) {
            throw JsonRules.bad("choices", "question_one_correct");
        }
    }

    /** Kiểm số lượng, nhãn, nội dung và trả số lựa chọn đúng. */
    static long countCorrect(List<QuestionDraft.ChoiceDraft> choices) {
        if (choices.size() < 2) {
            throw JsonRules.bad("choices", "question_min_choices");
        }
        if (choices.size() > 10) {
            throw JsonRules.bad("choices", "question_max_ten_choices");
        }
        Set<String> labels = new HashSet<>();
        long correct = 0;
        for (int i = 0; i < choices.size(); i++) {
            var c = choices.get(i);
            String at = "choices[" + i + "]";
            if (c.label() == null || c.label().isBlank() || c.label().length() > 10) {
                throw JsonRules.bad(at + ".label", "question_label");
            }
            if (!labels.add(c.label().strip())) {
                throw JsonRules.bad(at + ".label", "question_label_duplicate");
            }
            if (c.content() == null || c.content().isBlank()) {
                throw JsonRules.bad(at + ".content", "required");
            }
            correct += c.correct() ? 1 : 0;
        }
        return correct;
    }
}
