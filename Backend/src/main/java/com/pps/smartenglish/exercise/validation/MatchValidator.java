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
            throw JsonRules.bad("variant", "question_match_variant");
        }
        if (d.payload() == null || !d.payload().isObject()) {
            throw JsonRules.bad("payload", "question_object");
        }
        if (d.payload().has("item")) {
            single(d);
            return;
        }
        if (d.variant() != null) {
            throw JsonRules.bad("variant", "question_match_item", MatchVariant.fromCode(d.variant()).label());
        }
        list(d);
    }

    private static void list(QuestionDraft d) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("items", "options", "reuse", "scoring", "display"));
        JsonRules.scoring(payload);
        if (payload.has("display") && !Set.of("LINES", "BUTTONS").contains(payload.get("display").asText())) {
            throw JsonRules.bad("payload.display", "question_lines_or_buttons");
        }
        if (payload.has("reuse") && !payload.get("reuse").isBoolean()) {
            throw JsonRules.bad("payload.reuse", "question_boolean");
        }
        Set<String> items = JsonRules.idTextList(payload, "items", "payload", 1);
        Set<String> options = JsonRules.idTextList(payload, "options", "payload", "LINES".equals(payload.path("display").asText()) ? 1 : 2); // CONNECTIVE_MATCH cũ cho 1 vế phải

        JsonNode matches = JsonRules.object(d.answerKey(), "answerKey", Set.of("matches")).get("matches");
        if (matches == null || !matches.isObject() || !JsonRules.fieldNames(matches).equals(items)) {
            throw JsonRules.bad("answerKey.matches", "question_match_answers");
        }
        matches.fields().forEachRemaining(e -> {
            if (!e.getValue().isTextual() || !options.contains(e.getValue().asText())) {
                throw JsonRules.bad("answerKey.matches." + e.getKey(), "question_match_option");
            }
        });
    }

    private static void single(QuestionDraft d) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("item"));
        JsonRules.text(payload, "item", "payload", JsonRules.TEXT_MAX);
        JsonRules.text(JsonRules.object(d.answerKey(), "answerKey", Set.of("option")), "option", "answerKey", JsonRules.TEXT_MAX);
    }
}
