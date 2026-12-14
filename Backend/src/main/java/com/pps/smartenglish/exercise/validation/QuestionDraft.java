package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/** Dữ liệu soạn của một câu hỏi đã gom đủ (kể cả khi PATCH: trạng thái sau khi áp thay đổi). */
public record QuestionDraft(JsonNode payload, JsonNode answerKey, List<ChoiceDraft> choices, String variant, List<String> topicTags) {

    public QuestionDraft(JsonNode payload, JsonNode answerKey, List<ChoiceDraft> choices) {
        this(payload, answerKey, choices, null, List.of());
    }

    public record ChoiceDraft(String label, String content, String contentHtml, boolean correct, String explanation) {}
}
