package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Chọn trong câu (D-202): key/answer {spans:[{start,end,element}]}, so như tập hợp (không phụ thuộc thứ tự); điểm lẻ theo payload.scoring (mặc định PARTIAL, D-44). */
@Component
class PickInTextGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.PICK_IN_TEXT;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        Set<String> expected = spans(input.answerKey().path("spans"));
        return expected != null && expected.equals(spans(answer.path("spans")));
    }

    /** PARTIAL: số cụm đúng ÷ max(số cụm đáp án, số cụm đã chọn), cụm trùng chỉ tính một lần; ALL: đúng hết mới có điểm. Sai định dạng hoặc bỏ trống = 0. */
    @Override
    public BigDecimal credit(GradingInput input, JsonNode answer) {
        Set<String> expected = spans(input.answerKey().path("spans"));
        Set<String> given = spans(answer.path("spans"));
        if (expected == null || given == null) {
            return Credit.ZERO;
        }
        return PartialScoring.isAll(input.payload()) ? Credit.of(expected.equals(given)) : PartialScoring.credit(expected, given);
    }

    /** null khi sai định dạng, nên không bao giờ bằng tập đáp án hợp lệ. */
    private static Set<String> spans(JsonNode node) {
        if (!node.isArray()) {
            return null;
        }
        Set<String> out = new HashSet<>();
        for (JsonNode s : node) {
            Long start = JsonValues.integer(s.path("start"));
            Long end = JsonValues.integer(s.path("end"));
            String element = s.path("element").isTextual() ? s.path("element").asText() : null;
            if (start == null || end == null || element == null) {
                return null;
            }
            out.add(start + ":" + end + ":" + element);
        }
        return out;
    }
}
