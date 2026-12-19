package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.ArpabetPhones;
import com.pps.smartenglish.lessoncontent.phones.PronunciationLexicon;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Đọc to từ (D-240), như chuỗi âm của giải nghĩa từ (D-237): phones trống thì tra CMUdict theo word; có giá trị thì chuẩn hóa
 * (viết hoa, bỏ số dấu nhấn). Tra không ra hoặc chuỗi sai thì để validator báo lỗi.
 */
@Component
class PronounceWordPayload implements PayloadPreparer {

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
        return fill(payload, word -> lexicon.phonesFor(word).orElse(null));
    }

    /** Một lượt đọc từ điển cho mọi từ cần tra (CmuDict đọc lại cả file mỗi lần tra). */
    @Override
    public List<JsonNode> prepareAll(List<JsonNode> payloads) {
        Set<String> words = new HashSet<>();
        for (JsonNode p : payloads) {
            if (p.isObject() && blank(p.get("phones")) && p.path("word").isTextual()) {
                words.add(p.path("word").asText().strip());
            }
        }
        Map<String, String> found = words.isEmpty() ? Map.of() : lexicon.phonesFor(words);
        return payloads.stream().map(p -> fill(p, found::get)).toList();
    }

    private static JsonNode fill(JsonNode payload, Function<String, String> lookup) {
        if (!payload.isObject()) {
            return payload;
        }
        ObjectNode out = ((ObjectNode) payload).deepCopy();
        JsonNode word = out.get("word");
        JsonNode phones = out.get("phones");
        if (word != null && word.isTextual()) {
            out.put("word", word.asText().strip());
        }
        if (blank(phones)) {
            out.remove("phones");
            String found = word != null && word.isTextual() ? lookup.apply(word.asText().strip()) : null;
            if (found != null) {
                out.put("phones", found);
            }
        } else if (phones.isTextual()) {
            ArpabetPhones.normalise(phones.asText()).ifPresent(p -> out.put("phones", p));
        }
        return out;
    }

    private static boolean blank(JsonNode phones) {
        return phones == null || phones.isNull() || (phones.isTextual() && phones.asText().isBlank());
    }
}
