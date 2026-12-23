package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.lessoncontent.phones.Pronunciation;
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

/** D-240, D-242: dữ liệu soạn của câu Đọc to từ và bước tự điền chuỗi âm (IPA espeak) từ từ điển. */
class PronounceWordValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final PronounceWordValidator validator = new PronounceWordValidator();

    /** Từ điển giả đếm số lượt tra để kiểm nhập hàng loạt chỉ tra một lần. */
    private static final class FakeLexicon implements PronunciationLexicon {
        final Map<String, Pronunciation> words = Map.of("cat", new Pronunciation("k æ t", "K AE1 T"),
                "hello", new Pronunciation("h ə l oʊ", "HH AH0 L OW1"), "zzqy", new Pronunciation("z ɪ", null));
        final List<Collection<String>> batches = new ArrayList<>();
        int single;

        @Override
        public Optional<Pronunciation> pronunciationFor(String phrase) {
            single++;
            return Optional.ofNullable(words.get(phrase));
        }

        @Override
        public Map<String, Pronunciation> pronunciationsFor(Collection<String> phrases) {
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
        return String.valueOf(assertThrows(ApiException.class, r::run).getFields().keySet());
    }

    @Test
    void acceptsWordWithValidPhones() {
        assertDoesNotThrow(() -> check("{\"word\":\"cat\",\"phones\":\"k æ t\"}", null));
        assertDoesNotThrow(() -> check("{\"word\":\"ice cream\",\"phones\":\"aɪ s k ɹ iː m\"}", null));
        assertDoesNotThrow(() -> check("{\"word\":\"button\",\"phones\":\"b ʌ ʔ n̩\"}", null));
    }

    @Test
    void rejectsBadPayloads() {
        for (String bad : List.of("{\"phones\":\"k æ t\"}", "{\"word\":\"\",\"phones\":\"k æ t\"}", "{\"word\":\"123\",\"phones\":\"k æ t\"}",
                "{\"word\":\"" + "a".repeat(101) + "\",\"phones\":\"k æ t\"}", "{\"word\":\"cat\"}", "{\"word\":\"cat\",\"phones\":\"K AE T\"}",
                "{\"word\":\"cat\",\"phones\":\"kæt\"}", "{\"word\":\"cat\",\"phones\":\"k  æ t\"}", "{\"word\":\"cat\",\"phones\":5}",
                "{\"word\":\"cat\",\"phones\":\"k æ t\",\"accepted\":[\"x\"]}")) {
            assertThrows(ApiException.class, () -> check(bad, null), bad);
        }
        assertThrows(ApiException.class, () -> check("{\"word\":\"cat\",\"phones\":\"k æ t\"}", "{\"score\":80}"), "không có đáp án");
        assertTrue(details(() -> check("{\"word\":\"zzqx\"}", null)).contains("payload.phones"));
    }

    @Test
    void preparerFillsBlankPhonesAndNormalisesGivenOnes() {
        var lexicon = new FakeLexicon();
        var preparer = new PronounceWordPayload(lexicon);
        assertEquals("k æ t", preparer.prepare(j("{\"word\":\" cat \"}")).get("phones").asText());
        assertEquals("cat", preparer.prepare(j("{\"word\":\" cat \"}")).get("word").asText());
        assertEquals("k æ t", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"  \"}")).get("phones").asText());
        assertEquals("k æ t", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\" k   æ t \"}")).get("phones").asText());
        assertEquals("ɡ æ t", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"g æ t\"}")).get("phones").asText(), "g Latin thành ɡ IPA");
        assertEquals("K AE T", preparer.prepare(j("{\"word\":\"cat\",\"phones\":\"K AE T\"}")).get("phones").asText(), "chuỗi sai để validator báo");
        assertTrue(preparer.prepare(j("{\"word\":\"zzqx\",\"phones\":null}")).path("phones").isMissingNode());
        var input = j("{\"word\":\"cat\"}");
        preparer.prepare(input);
        assertTrue(input.path("phones").isMissingNode(), "không sửa payload gốc");
    }

    @Test
    void preparerFillsStressedPhonesFromTheDictionaryOfTheWord() {
        var preparer = new PronounceWordPayload(new FakeLexicon());
        assertEquals("HH AH0 L OW1", preparer.prepare(j("{\"word\":\"hello\"}")).get("stressedPhones").asText());
        // giá trị máy khách gửi lên bị thay bằng giá trị máy chủ tính
        assertEquals("K AE1 T", preparer.prepare(j("{\"word\":\"cat\",\"stressedPhones\":\"K AE2 T\"}")).get("stressedPhones").asText());
        // D-242: sửa tay chuỗi chấm thì hiển thị vẫn theo CMUdict của từ
        var typed = preparer.prepare(j("{\"word\":\"hello\",\"phones\":\"h ɛ l oʊ\"}"));
        assertEquals("h ɛ l oʊ", typed.get("phones").asText());
        assertEquals("HH AH0 L OW1", typed.get("stressedPhones").asText());
        assertTrue(preparer.prepare(j("{\"word\":\"zzqy\"}")).path("stressedPhones").isMissingNode(), "có trong espeak, không có CMUdict");
        assertTrue(preparer.prepare(j("{\"word\":\"zzqx\"}")).path("stressedPhones").isMissingNode());
    }

    @Test
    void validatorChecksStressedPhonesFormat() {
        assertDoesNotThrow(() -> check("{\"word\":\"hello\",\"phones\":\"h ə l oʊ\",\"stressedPhones\":\"HH AH0 L OW1\"}", null));
        assertDoesNotThrow(() -> check("{\"word\":\"ice cream\",\"phones\":\"aɪ s k ɹ iː m\",\"stressedPhones\":\"AY1 S | K R IY1 M\"}", null));
        for (String bad : List.of("\"hh ah0 l ow1\"", "\"HH AH0 | | L OW1\"", "\"HH AH3\"", "5")) {
            assertTrue(details(() -> check("{\"word\":\"hello\",\"phones\":\"h ə l oʊ\",\"stressedPhones\":" + bad + "}", null))
                    .contains("payload.stressedPhones"), bad);
        }
    }

    @Test
    void bulkPreparationReadsTheLexiconOnce() {
        var lexicon = new FakeLexicon();
        var preparers = new PayloadPreparers(List.of(new PronounceWordPayload(lexicon)));
        var out = new PronounceWordPayload(lexicon).prepareAll(List.of(j("{\"word\":\"cat\"}"), j("{\"word\":\"hello\"}"),
                j("{\"word\":\"zzqx\"}"), j("{\"word\":\"cat\",\"phones\":\"k æ t\"}")));
        assertEquals(1, lexicon.batches.size());
        assertEquals(0, lexicon.single);
        assertEquals("k æ t", out.get(0).get("phones").asText());
        assertEquals("h ə l oʊ", out.get(1).get("phones").asText());
        assertTrue(out.get(2).path("phones").isMissingNode());
        assertEquals("k æ t", preparers.prepare(QuestionType.PRONOUNCE_WORD, j("{\"word\":\"cat\"}"))
                .get("phones").asText());
        assertEquals(j("{\"x\":1}"), preparers.prepare(QuestionType.GAP_FILL, j("{\"x\":1}")), "dạng khác giữ nguyên");
    }
}
