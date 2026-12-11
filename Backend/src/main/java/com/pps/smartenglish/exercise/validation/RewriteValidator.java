package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Viết lại câu (D-202): payload {sentence, requiredWord?, requiredElement?}, phải có ít nhất một trong hai; requiredElement là mã yếu tố
 * ngữ pháp có thật. answerKey không bắt buộc (RewriteRules chấp nhận key null: câu không khớp luật sẽ do Cam chấm), nếu có thì chỉ {accepted: [chuỗi]}.
 */
@Component
class RewriteValidator implements QuestionValidator {

    @Override
    public QuestionType type() {
        return QuestionType.REWRITE;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("sentence", "requiredWord", "requiredElement"));
        JsonRules.text(payload, "sentence", "payload");
        if (!payload.has("requiredWord") && !payload.has("requiredElement")) {
            throw JsonRules.bad("payload", "Cần ít nhất một trong requiredWord và requiredElement");
        }
        if (payload.has("requiredWord")) {
            JsonRules.text(payload, "requiredWord", "payload");
        }
        if (payload.has("requiredElement") && !grammarCodes.contains(JsonRules.text(payload, "requiredElement", "payload"))) {
            throw JsonRules.bad("payload.requiredElement", "Mã yếu tố ngữ pháp không tồn tại");
        }
        if (d.answerKey() != null) {
            JsonNode key = JsonRules.object(d.answerKey(), "answerKey", Set.of("accepted"));
            if (key.has("accepted")) {
                JsonRules.acceptedTexts(JsonRules.array(key, "accepted", "answerKey", 0), "answerKey.accepted");
            }
        }
    }
}
