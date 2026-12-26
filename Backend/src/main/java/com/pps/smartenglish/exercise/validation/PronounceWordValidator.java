package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.IpaPhones;
import com.pps.smartenglish.lessoncontent.phones.StressedPhones;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Đọc to từ (D-240): payload {word (từ hoặc cụm ngắn, ≤ 100 ký tự), phones (token IPA espeak, D-242, đã điền từ từ điển hoặc người
 * soạn nhập), stressedPhones (tùy chọn, D-241: ARPAbet có dấu nhấn của CMUdict để hiển thị IPA, máy chủ tự điền)}; không có answerKey vì máy chủ quyết đúng/sai theo điểm và ngưỡng cấu hình. phones được gửi cho học viên để máy khách chấm.
 */
@Component
class PronounceWordValidator implements QuestionValidator {

    static final int WORD_MAX = 100;

    @Override
    public QuestionType type() {
        return QuestionType.PRONOUNCE_WORD;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("word", "phones", PronounceWordPayload.STRESSED));
        String word = JsonRules.text(payload, "word", "payload", WORD_MAX);
        if (word.codePoints().noneMatch(Character::isLetter)) {
            throw JsonRules.bad("payload.word", "question_word_letter");
        }
        JsonNode phones = payload.get("phones");
        if (phones == null) {
            throw JsonRules.bad("payload.phones", "question_phones_not_found", word);
        }
        if (!phones.isTextual() || !IpaPhones.normalise(phones.asText()).map(phones.asText()::equals).orElse(false)) {
            throw JsonRules.bad("payload.phones", "question_phones_invalid", IpaPhones.MAX_PHONES);
        }
        JsonNode stressed = payload.get(PronounceWordPayload.STRESSED);
        if (stressed != null && !(stressed.isTextual()
                && StressedPhones.normalise(stressed.asText()).map(stressed.asText()::equals).orElse(false))) {
            throw JsonRules.bad("payload." + PronounceWordPayload.STRESSED, "question_stress_invalid");
        }
        JsonRules.requireNone(d.answerKey(), "answerKey", "question_pronounce_no_key");
    }
}
