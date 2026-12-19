package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.PronunciationLexicon;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** D-240: dữ liệu soạn của câu Đọc to từ và bước tự điền chuỗi âm từ từ điển. */
class PronounceWordValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final PronounceWordValidator validator = new PronounceWordValidator();

    /** Từ điển giả đếm số lượt tra để kiểm nhập hàng loạt chỉ tra một lần. */
    private static final class FakeLexicon implements PronunciationLexicon {
        final Map<String, String> words = Map.of("cat", "K AE T", "hello", "HH AH L OW");
        final List<Collection<String>> batches = new ArrayList<>();
        int single;

        public Optional<String> phonesFor(String phrase) {
            single++;
            return Optional.ofNullable(words.get(phrase));
        }

        public Map<String, String> phonesFor(Collection<String> phrases) {
            batches.add(phrases);
            return phrases.stream().filter(words::containsKey).collect(Collectors.toMap(p -> p, words::get));
        }
    }

    private static JsonNode j(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void check(String payload, String key) {
        validator.validate(new QuestionDraft(j(payload), key == null ? null : j(key), List.of()), Set.of());
    }

    private static String details(Runnable r) {
        return String.valueOf(assertThrows(ApiException.class, r::run).getDetails());
    }

    @Test
    void acceptsWordWithValidPhones() {
        assertDoesNotThrow(() -> check("{\"word\":\"cat\",\"phones\":\"K AE T\"}", null));
        assertDoesNotThrow(() -> check("{\"word\":\"ice cream\",\"phones\":\"AY S K R IY M\"}", null));
    }

    @Test
    void rejectsBadPayloads() {
        for (String bad : List.of("{\"phones\":\"K AE T\"}", "{\"word\":\"\",\"phones\":\"K AE T\"}", "{\"word\":\"123\",\"phones\":\"K AE T\"}",
                "{\"word\":\"" + "a".repeat(101) + "\",\"phones\":\"K AE T\"}", "{\"word\":\"cat\"}", "{\"word\":\"cat\",\"phones\":\"K AE1 T\"}",
                "{\"word\":\"cat\",\"phones\":\"K XX T\"}", "{\"word\":\"cat\",\"phones\":5}", "{\"word\":\"cat\",\"phones\":\"K AE T\",\"accepted\":[\"x\"]}")) {
            assertThrows(ApiException.class, () -> check(bad, null), bad);
        }
        assertThrows(ApiException.class, () -> check("{\"word\":\"cat\",\"phones\":\"K AE T\"}", "{\"score\":80}"), "không có đáp án");
        assertTrue(details(() -> check("{\"word\":\"zzqx\"}", null)).contains("payload.phones"));
    }

    @Test
    void preparerFillsBlankPhonesAndNormalisesGivenOnes() {
        var lexicon = new FakeLexicon();
        var preparer = new PronounceWordPayload(lexicon);
        assertEquals("K AE T", preparer.prepare(j("{\"word\":\" cat \"}")).get("phones").asText());
        assertEquals("cat", preparer.prepare(j("{\"word\":\" cat \"}")).get("word").asText());
        assertEquals("K AE T", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"  \"}")).get("phones").asText());
        assertEquals("K AE T", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"k ae1 t\"}")).get("phones").asText());
        assertEquals("K XX", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"K XX\"}")).get("phones").asText(), "chuỗi sai để validator báo");
        assertTrue(preparer.prepare(j("{\"word\":\"zzqx\",\"phones\":null}")).path("phones").isMissingNode());
        var input = j("{\"word\":\"cat\"}");
        preparer.prepare(input);
        assertTrue(input.path("phones").isMissingNode(), "không sửa payload gốc");
    }

    @Test
    void bulkPreparationReadsTheLexiconOnce() {
        var lexicon = new FakeLexicon();
        var preparers = new PayloadPreparers(List.of(new PronounceWordPayload(lexicon)));
        var out = new PronounceWordPayload(lexicon).prepareAll(List.of(j("{\"word\":\"cat\"}"), j("{\"word\":\"hello\"}"),
                j("{\"word\":\"zzqx\"}"), j("{\"word\":\"cat\",\"phones\":\"K AE T\"}")));
        assertEquals(1, lexicon.batches.size());
        assertEquals(0, lexicon.single);
        assertEquals("K AE T", out.get(0).get("phones").asText());
        assertEquals("HH AH L OW", out.get(1).get("phones").asText());
        assertTrue(out.get(2).path("phones").isMissingNode());
        assertEquals("K AE T", preparers.prepare(QuestionType.PRONOUNCE_WORD, j("{\"word\":\"cat\"}"))
                .get("phones").asText());
        assertEquals(j("{\"x\":1}"), preparers.prepare(QuestionType.GAP_FILL, j("{\"x\":1}")), "dạng khác giữ nguyên");
    }
}
