package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.GapFillVariant;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Điền chỗ trống (D-202). Cách A: key {gaps:{id:{accepted}|{option}}}, answer {gaps:{id:chữ|id}}, điểm lẻ theo chỗ (scoring).
 * Cách B (payload có slot): key {accepted}|{option}, answer {value}. Chữ gõ so bằng TextMatch; riêng DICTATION bỏ mọi dấu câu.
 * Id lựa chọn so sau khi bỏ khoảng trắng đầu cuối, không phân biệt hoa thường.
 */
@Component
class GapFillGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.GAP_FILL;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        JsonNode payload = input.payload();
        if (payload == null || input.answerKey() == null) {
            return false;
        }
        if (payload.has("slot")) {
            return gap(payload.path("mode").asText(), payload, input.answerKey(), answer.path("value"), dropPunct(input));
        }
        JsonNode given = answer.path("gaps");
        int expected = input.answerKey().path("gaps").size();
        return given.isObject() && given.size() == expected && hits(input, given) == expected && expected > 0;
    }

    @Override
    public BigDecimal credit(GradingInput input, JsonNode answer) {
        JsonNode payload = input.payload();
        if (payload == null || payload.has("slot")) {
            return Credit.of(isCorrect(input, answer));
        }
        JsonNode given = answer.path("gaps");
        JsonNode expected = input.answerKey() == null ? null : input.answerKey().path("gaps");
        if (expected == null || !expected.isObject() || expected.isEmpty() || !given.isObject()) {
            return Credit.ZERO;
        }
        return PartialScoring.credit(payload, hits(input, given), expected.size(), given.size());
    }

    /** Số chỗ trống Cách A trả lời đúng. */
    private static int hits(GradingInput input, JsonNode given) {
        Map<String, JsonNode> gaps = new HashMap<>();
        input.payload().path("gaps").forEach(g -> gaps.put(g.path("id").asText(), g));
        int hits = 0;
        for (var e : input.answerKey().path("gaps").properties()) {
            JsonNode g = gaps.get(e.getKey());
            if (g != null && gap(g.path("mode").asText(), g, e.getValue(), given.get(e.getKey()), dropPunct(input))) {
                hits++;
            }
        }
        return hits;
    }

    /** owner là payload (B) hoặc phần tử gaps (A): giữ mode và maxWords của chỗ trống. */
    private static boolean gap(String mode, JsonNode owner, JsonNode key, JsonNode given, boolean dropPunct) {
        if ("TYPE".equals(mode)) {
            return TextMatch.matches(given, key.path("accepted"), dropPunct, JsonValues.integer(owner.path("maxWords")));
        }
        String want = JsonValues.normalized(key.path("option"));
        return want != null && want.equals(JsonValues.normalized(given));
    }

    private static boolean dropPunct(GradingInput input) {
        return GapFillVariant.isDictation(input.variant());
    }
}
