package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Sắp xếp (D-202). payload {units:[{id,text}], join: SPACE|NONE}, key {accepted:[chuỗi]}, answer {order:[id]}. Phải dùng đủ mọi khối đúng
 * một lần; ghép chữ theo thứ tự đã xếp rồi so TextMatch với accepted, nên hai khối trùng chữ đổi chỗ vẫn đúng.
 * Cố ý (D-202): chấm theo chữ ghép chứ không theo id, nên vài bài sai cũ (khối chỉ khác hoa thường, dấu câu cuối đổi chỗ...) nay thành đúng.
 */
@Component
class OrderGrader implements QuestionGrader {

    @Override
    public QuestionType type() {
        return QuestionType.ORDER;
    }

    @Override
    public boolean isCorrect(GradingInput input, JsonNode answer) {
        JsonNode units = input.payload() == null ? null : input.payload().path("units");
        JsonNode order = answer.path("order");
        if (input.answerKey() == null || units == null || !units.isArray() || !order.isArray() || order.size() != units.size()
                || units.size() > QuestionType.MAX_ORDER_UNITS) {
            return false;
        }
        Map<String, String> textOf = new HashMap<>();
        units.forEach(u -> textOf.put(JsonValues.scalar(u.path("id")), u.path("text").asText("")));
        Set<String> used = new HashSet<>();
        var parts = new ArrayList<String>();
        for (JsonNode id : order) {
            String key = JsonValues.scalar(id);
            if (key == null || !textOf.containsKey(key) || !used.add(key)) {
                return false;
            }
            parts.add(textOf.get(key));
        }
        String joined = String.join("NONE".equals(input.payload().path("join").asText()) ? "" : " ", parts);
        // Chữ ghép do máy chủ dựng từ khối đã lưu (không phải đầu vào học viên) nên không áp trần MAX_CHARS của TextMatch.matches.
        return TextMatch.matchingAnswer(TextMatch.normalize(joined, false), input.answerKey().path("accepted"), false) != null;
    }
}
