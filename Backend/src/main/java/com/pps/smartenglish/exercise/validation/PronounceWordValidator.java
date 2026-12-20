package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.ArpabetPhones;
import com.pps.smartenglish.lessoncontent.phones.StressedPhones;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Đọc to từ (D-240): payload {word (từ hoặc cụm ngắn, ≤ 100 ký tự), phones (ARPAbet không dấu nhấn, đã điền từ CMUdict hoặc người
 * soạn nhập), stressedPhones (tùy chọn, D-241: bản còn dấu nhấn để hiển thị IPA, máy chủ tự điền)}; không có answerKey vì máy chủ quyết đúng/sai theo điểm và ngưỡng cấu hình. phones được gửi cho học viên để máy khách chấm.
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
            throw JsonRules.bad("payload.word", "Phải có ít nhất một chữ cái");
        }
        JsonNode phones = payload.get("phones");
        if (phones == null) {
            throw JsonRules.bad("payload.phones", "Không tìm thấy «" + word + "» trong từ điển CMUdict: nhập chuỗi âm ARPAbet, ví dụ K AE T");
        }
        if (!phones.isTextual() || !ArpabetPhones.normalise(phones.asText()).map(phones.asText()::equals).orElse(false)) {
            throw JsonRules.bad("payload.phones", "Chuỗi âm không hợp lệ: chỉ dùng " + ArpabetPhones.PHONES.size()
                    + " âm ARPAbet (ví dụ HH AH L OW), cách nhau dấu cách, tối đa " + ArpabetPhones.MAX_PHONES + " âm");
        }
        JsonNode stressed = payload.get(PronounceWordPayload.STRESSED);
        if (stressed != null && !(stressed.isTextual()
                && StressedPhones.normalise(stressed.asText()).filter(stressed.asText()::equals)
                        .flatMap(StressedPhones::toPhones).map(phones.asText()::equals).orElse(false))) {
            throw JsonRules.bad("payload." + PronounceWordPayload.STRESSED, "Chuỗi âm có dấu nhấn không khớp chuỗi âm chấm điểm");
        }
        JsonRules.requireNone(d.answerKey(), "answerKey", "Dạng Đọc to từ không có đáp án: chấm theo điểm phát âm");
    }
}
