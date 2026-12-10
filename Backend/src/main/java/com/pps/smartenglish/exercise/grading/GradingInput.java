package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;

/**
 * Dữ liệu chấm của một câu: đáp án, id lựa chọn đúng, cấu hình riêng và biến thể.
 */
public record GradingInput(JsonNode answerKey, Set<Long> correctChoiceIds, JsonNode payload, String variant) {

    public GradingInput(JsonNode answerKey, Set<Long> correctChoiceIds) {
        this(answerKey, correctChoiceIds, null, null);
    }

    public GradingInput(JsonNode answerKey, Set<Long> correctChoiceIds, JsonNode payload) {
        this(answerKey, correctChoiceIds, payload, null);
    }
}
