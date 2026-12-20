package com.pps.smartenglish.lessoncontent.phones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-242: từ điển espeak đóng gói, bộ token IPA và nguồn phát âm của CMS (chấm theo espeak, hiển thị theo CMUdict). */
class EspeakLexiconTest {

    private static final EspeakLexicon ESPEAK = EspeakLexicon.classpath();

    @Test
    void looksUpPhrasesWithTheSameWordSplittingAsCmuDict() {
        Map<String, String> found = ESPEAK.phonesFor(List.of("Hello", "good morning", "ice-cream", "students'", "button", "hello zzyzxq", "  "));
        assertEquals("h ə l oʊ", found.get("Hello"));
        assertEquals("ɡ ʊ d m ɔːɹ n ɪ ŋ", found.get("good morning"));
        assertEquals("aɪ s k ɹ iː m", found.get("ice-cream"), "mục có gạch nối tra nguyên dạng trước");
        assertEquals("s t uː d ə n t s", found.get("students'"));
        assertEquals("b ʌ ʔ n̩", found.get("button"));
        assertFalse(found.containsKey("hello zzyzxq"), "thiếu một từ là bỏ cả cụm");
        assertFalse(found.containsKey("  "));
    }

    /** Mọi token trong file phải thuộc IpaPhones.PHONES: sinh lại từ điển mà quên cập nhật bộ token thì test này báo. */
    @Test
    void everyTokenOfTheBundledLexiconIsInTheInventory() throws Exception {
        Set<String> seen = new HashSet<>();
        int rows = 0;
        try (var in = new BufferedReader(new InputStreamReader(
                getClass().getClassLoader().getResourceAsStream(EspeakLexicon.RESOURCE), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("#")) {
                    continue;
                }
                rows++;
                for (String t : line.split("\t")[1].split(" ")) {
                    seen.add(t);
                }
            }
        }
        assertTrue(rows > 100_000, "đủ danh sách từ CMUdict");
        assertEquals(IpaPhones.PHONES, seen);
    }

    @Test
    void ipaPhonesNormaliseOrReject() {
        assertEquals(Optional.of("h ə l oʊ"), IpaPhones.normalise("  h   ə l\toʊ "));
        assertEquals(Optional.of("ɡ ʊ d"), IpaPhones.normalise("g ʊ d"));
        // n + dấu kết hợp U+0329 giữ nguyên; dạng tách NFD của ký tự có dấu được gộp
        assertEquals(Optional.of("b ʌ ʔ n̩"), IpaPhones.normalise("b ʌ ʔ n\u0329"));
        for (String bad : new String[] {null, "", "  ", "HH AH L OW", "həloʊ", "h ə x̩", "ə ".repeat(61)}) {
            assertTrue(IpaPhones.normalise(bad).isEmpty(), String.valueOf(bad));
        }
        assertTrue(IpaPhones.normalise("ə ".repeat(60)).isPresent());
    }

    @Test
    void modelLexiconScoresWithEspeakAndDisplaysWithCmuDict() {
        var lexicon = ModelLexicon.classpath();
        Map<String, Pronunciation> found = lexicon.pronunciationsFor(List.of("about", "good morning", "zzyzxq"));
        assertEquals(new Pronunciation("ɐ b aʊ t", "AH0 B AW1 T"), found.get("about"));
        assertEquals(new Pronunciation("ɡ ʊ d m ɔːɹ n ɪ ŋ", "G UH1 D | M AO1 R N IH0 NG"), found.get("good morning"));
        assertNull(found.get("zzyzxq"));
        assertEquals(Optional.of("h ə l oʊ"), lexicon.phonesFor("hello"));
    }
}
