package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.MatchVariant;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Nối cặp (D-202). Cách A: payload {items[], options[], reuse?, scoring?, display? LINES|BUTTONS} (phần tử {id,text}), key {matches:{itemId:optionId}}, mọi mục có đáp án.
 * Cách B (payload có item): payload {item}, key {option}; id lựa chọn chỉ kiểm chéo được với bố cục của nhóm ở GroupLayoutCheck.
 * Id so nguyên văn. Key lặp lựa chọn không bị chặn: reuse chỉ điều khiển màn làm bài.
 */
@Component
class MatchValidator implements QuestionValidator {

    @Override
    public QuestionType type() {
        return QuestionType.MATCH;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        if (d.variant() != null && MatchVariant.fromCode(d.variant()) == null) {
            throw JsonRules.bad("variant", "Biến thể không hợp lệ cho dạng Nối cặp");
        }
        if (d.payload() == null || !d.payload().isObject()) {
            throw JsonRules.bad("payload", "Phải là một object");
        }
        if (d.payload().has("item")) {
            single(d);
            return;
        }
        if (d.variant() != null) {
            throw JsonRules.bad("variant", "Biến thể " + MatchVariant.fromCode(d.variant()).label() + " cần câu có payload.item (danh sách nằm ở bố cục nhóm)");
        }
        list(d);
    }

    private static void list(QuestionDraft d) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("items", "options", "reuse", "scoring", "display"));
        JsonRules.scoring(payload);
        if (payload.has("display") && !Set.of("LINES", "BUTTONS").contains(payload.get("display").asText())) {
            throw JsonRules.bad("payload.display", "Chỉ nhận LINES hoặc BUTTONS");
        }
        if (payload.has("reuse") && !payload.get("reuse").isBoolean()) {
            throw JsonRules.bad("payload.reuse", "Phải là true hoặc false");
        }
        Set<String> items = JsonRules.idTextList(payload, "items", "payload", 1);
        Set<String> options = JsonRules.idTextList(payload, "options", "payload", "LINES".equals(payload.path("display").asText()) ? 1 : 2); // CONNECTIVE_MATCH cũ cho 1 vế phải

        JsonNode matches = JsonRules.object(d.answerKey(), "answerKey", Set.of("matches")).get("matches");
        if (matches == null || !matches.isObject() || !JsonRules.fieldNames(matches).equals(items)) {
            throw JsonRules.bad("answerKey.matches", "Phải có đúng một đáp án cho mỗi mục trong payload.items");
        }
        matches.fields().forEachRemaining(e -> {
            if (!e.getValue().isTextual() || !options.contains(e.getValue().asText())) {
                throw JsonRules.bad("answerKey.matches." + e.getKey(), "Phải là id có trong payload.options");
            }
        });
    }

    private static void single(QuestionDraft d) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("item"));
        JsonRules.text(payload, "item", "payload", JsonRules.TEXT_MAX);
        JsonRules.text(JsonRules.object(d.answerKey(), "answerKey", Set.of("option")), "option", "answerKey", JsonRules.TEXT_MAX);
    }
}
