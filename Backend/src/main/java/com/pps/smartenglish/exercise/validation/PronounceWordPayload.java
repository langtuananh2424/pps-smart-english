package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.ArpabetPhones;
import com.pps.smartenglish.lessoncontent.phones.Pronunciation;
import com.pps.smartenglish.lessoncontent.phones.PronunciationLexicon;
import com.pps.smartenglish.lessoncontent.phones.StressedPhones;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Đọc to từ (D-240), như chuỗi âm của giải nghĩa từ (D-237): phones trống thì tra CMUdict theo word; có giá trị thì chuẩn hóa
 * (viết hoa, bỏ số dấu nhấn). Tra không ra hoặc chuỗi sai thì để validator báo lỗi. stressedPhones (D-241) luôn do máy chủ tính lại:
 * bản từ điển nếu khớp phones, không thì dấu nhấn người soạn gõ, không có thì bỏ khóa.
 */
@Component
class PronounceWordPayload implements PayloadPreparer {

    static final String STRESSED = "stressedPhones";

    private final PronunciationLexicon lexicon;

    PronounceWordPayload(PronunciationLexicon lexicon) {
        this.lexicon = lexicon;
    }

    @Override
    public QuestionType type() {
        return QuestionType.PRONOUNCE_WORD;
    }

    @Override
    public JsonNode prepare(JsonNode payload) {
        return fill(payload, word -> lexicon.pronunciationFor(word).orElse(null));
    }

    /** Một lượt đọc từ điển cho mọi từ cần tra (CmuDict đọc lại cả file mỗi lần tra). */
    @Override
    public List<JsonNode> prepareAll(List<JsonNode> payloads) {
        Set<String> words = new HashSet<>();
        for (JsonNode p : payloads) {
            if (p.isObject() && p.path("word").isTextual()) {
                words.add(p.path("word").asText().strip());
            }
        }
        Map<String, Pronunciation> found = words.isEmpty() ? Map.of() : lexicon.pronunciationsFor(words);
        return payloads.stream().map(p -> fill(p, found::get)).toList();
    }

    private static JsonNode fill(JsonNode payload, Function<String, Pronunciation> lookup) {
        if (!payload.isObject()) {
            return payload;
        }
        ObjectNode out = ((ObjectNode) payload).deepCopy();
        JsonNode word = out.get("word");
        JsonNode phones = out.get("phones");
        if (word != null && word.isTextual()) {
            out.put("word", word.asText().strip());
        }
        out.remove(STRESSED);
        Pronunciation dict = word != null && word.isTextual() ? lookup.apply(word.asText().strip()) : null;
        String typed = phones != null && phones.isTextual() ? phones.asText() : null;
        if (blank(phones)) {
            out.remove("phones");
            if (dict != null) {
                out.put("phones", dict.phones());
            }
        } else if (typed != null) {
            ArpabetPhones.normalise(typed).ifPresent(p -> out.put("phones", p));
        }
        JsonNode filled = out.get("phones");
        String stressed = filled != null && filled.isTextual() ? StressedPhones.resolve(filled.asText(), dict, typed) : null;
        if (stressed != null) {
            out.put(STRESSED, stressed);
        }
        return out;
    }

    private static boolean blank(JsonNode phones) {
        return phones == null || phones.isNull() || (phones.isTextual() && phones.asText().isBlank());
    }
}
