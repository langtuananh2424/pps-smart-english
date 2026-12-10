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
        JsonRules.requireNone(QuestionValidators.normalize(d.payload()), "payload", "Trắc nghiệm một đáp án không có cấu hình riêng");
        JsonRules.requireNone(QuestionValidators.normalize(d.answerKey()), "answerKey", "Đáp án trắc nghiệm nằm ở danh sách lựa chọn");
        if (countCorrect(d.choices()) != 1) {
            throw JsonRules.bad("choices", "Phải có đúng 1 lựa chọn đúng");
        }
    }

    /** Kiểm số lượng, nhãn, nội dung và trả số lựa chọn đúng. */
    static long countCorrect(List<QuestionDraft.ChoiceDraft> choices) {
        if (choices.size() < 2) {
            throw JsonRules.bad("choices", "Cần ít nhất 2 lựa chọn");
        }
        if (choices.size() > 10) {
            throw JsonRules.bad("choices", "Tối đa 10 lựa chọn");
        }
        Set<String> labels = new HashSet<>();
        long correct = 0;
        for (int i = 0; i < choices.size(); i++) {
            var c = choices.get(i);
            String at = "choices[" + i + "]";
            if (c.label() == null || c.label().isBlank() || c.label().length() > 10) {
                throw JsonRules.bad(at + ".label", "Bắt buộc, tối đa 10 ký tự");
            }
            if (!labels.add(c.label().strip())) {
                throw JsonRules.bad(at + ".label", "Nhãn bị lặp");
            }
            if (c.content() == null || c.content().isBlank()) {
                throw JsonRules.bad(at + ".content", "Bắt buộc");
            }
            correct += c.correct() ? 1 : 0;
        }
        return correct;
    }
}
