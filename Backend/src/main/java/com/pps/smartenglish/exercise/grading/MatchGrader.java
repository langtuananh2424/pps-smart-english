package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Nối cặp (D-202). Cách A: key/answer {matches:{itemId:optionId}}, đủ mọi mục không thừa, điểm lẻ theo payload.scoring (mặc định PARTIAL),
 * mục chưa trả lời là sai. Cách B (payload có item): key {option}, answer {value}. Id so nguyên văn.
 */
@Component
class MatchGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.MATCH;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        if (input.answerKey() == null) {
            return false;
        }
        if (input.payload() != null && input.payload().has("item")) {
            String want = JsonValues.text(input.answerKey().path("option"));
            return want != null && want.equals(JsonValues.text(answer.path("value")));
        }
        JsonNode expected = input.answerKey().path("matches");
        JsonNode given = answer.path("matches");
        return expected.isObject() && given.isObject() && !expected.isEmpty() && expected.size() == given.size() && hits(expected, given) == expected.size();
    }

    @Override
    public BigDecimal credit(GradingInput input, JsonNode answer) {
        if (input.payload() != null && input.payload().has("item") || input.answerKey() == null) {
            return Credit.of(isCorrect(input, answer));
        }
        return PartialScoring.credit(input.payload(), input.answerKey().path("matches"), answer.path("matches"), JsonValues::scalar, isCorrect(input, answer));
    }

    private static int hits(JsonNode expected, JsonNode given) {
        int hits = 0;
        for (var e : expected.properties()) {
            String want = JsonValues.scalar(e.getValue());
            if (want != null && want.equals(JsonValues.scalar(given.get(e.getKey())))) {
                hits++;
            }
        }
        return hits;
    }
}
