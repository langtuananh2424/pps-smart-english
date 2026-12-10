package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Set;

/**
 * Cơ sở cho các dạng chọn một giá trị trong layout của nhóm. Id được kiểm chéo khi lưu (GroupLayoutCheck).
 */
abstract class PickValidator implements QuestionValidator {

    private final QuestionType type;
    private final Set<String> payloadFields;
    private final String keyField;

    PickValidator(QuestionType type, Set<String> payloadFields, String keyField) {
        this.type = type;
        this.payloadFields = payloadFields;
        this.keyField = keyField;
    }

    @Override
    public QuestionType type() {
        return type;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", payloadFields);
        payloadFields.forEach(f -> JsonRules.text(payload, f, "payload", JsonRules.TEXT_MAX));
        JsonNode key = JsonRules.object(d.answerKey(), "answerKey", Set.of(keyField));
        JsonRules.text(key, keyField, "answerKey", JsonRules.TEXT_MAX);
    }
}
