package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.TrueFalseVariant;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Đúng/Sai: biến thể xác định bộ giá trị của đáp án. */
@Component
class TrueFalseValidator implements QuestionValidator {

    @Override
    public QuestionType type() {
        return QuestionType.TRUE_FALSE;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        TrueFalseVariant variant = TrueFalseVariant.fromCode(d.variant());
        if (variant == null) {
            throw JsonRules.bad("variant", "Chọn biến thể Đúng / Sai");
        }
        if (QuestionValidators.normalize(d.payload()) != null) {
            JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("statement"));
            if (payload.has("statement")) {
                JsonNode statement = payload.get("statement");
                if (!statement.isTextual() || statement.textValue().length() > JsonRules.TEXT_MAX) {
                    throw JsonRules.bad("payload.statement", "Phải là chuỗi tối đa " + JsonRules.TEXT_MAX + " ký tự");
                }
            }
        }
        JsonNode key = JsonRules.object(d.answerKey(), "answerKey", Set.of("value"));
        if (!variant.options().contains(JsonRules.text(key, "value", "answerKey"))) {
            throw JsonRules.bad("answerKey.value", "Đáp án phải thuộc biến thể đã chọn");
        }
    }
}
