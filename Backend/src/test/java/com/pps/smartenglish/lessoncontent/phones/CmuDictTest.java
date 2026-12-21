package com.pps.smartenglish.lessoncontent.phones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** FR-AI-05 (D-237): tra CMUdict và chuẩn hóa chuỗi âm 39 âm ARPAbet. */
class CmuDictTest {

    private static final String SAMPLE = """
            ;;; chú thích kiểu cũ
            'cause K AH0 Z
            co-op K OW1 AA2 P
            don't D OW1 N T
            hello HH AH0 L OW1
            hello(2) HH EH0 L OW1
            in IH0 N
            order AO1 R D ER0
            read R EH1 D
            read(2) R IY1 D
            student S T UW1 D AH0 N T
            to T UW1
            well W EH1 L
            known N OW1 N
            aalborg AO1 L B AO0 R G # place, danish
            """;

    private final AtomicInteger opened = new AtomicInteger();
    private final CmuDict dict = new CmuDict(() -> {
        opened.incrementAndGet();
        return new ByteArrayInputStream(SAMPLE.getBytes(StandardCharsets.UTF_8));
    });

    @Test
    void singleWordStripsStressAndTakesFirstPronunciation() {
        assertEquals(Optional.of("HH AH L OW"), dict.phonesFor("Hello"));
        assertEquals(Optional.of("R EH D"), dict.phonesFor("read")); // bỏ qua read(2)
    }

    @Test
    void phraseJoinsWordsAndHyphenSplitsWords() {
        assertEquals(Optional.of("IH N AO R D ER T UW"), dict.phonesFor("  In order  to "));
        assertEquals(Optional.of("W EH L N OW N"), dict.phonesFor("well-known"));
        assertEquals(Optional.of("D OW N T"), dict.phonesFor("Don’t")); // nháy cong như nháy thẳng
        assertEquals(Optional.of("HH AH L OW"), dict.phonesFor("Hello!"));
    }

    @Test
    void stressedFormKeepsCmuStressAndSeparatesWords() {
        assertEquals(Optional.of(new Pronunciation("HH AH L OW", "HH AH0 L OW1")), dict.pronunciationFor("Hello!"));
        assertEquals(Optional.of(new Pronunciation("IH N AO R D ER T UW", "IH0 N | AO1 R D ER0 | T UW1")), dict.pronunciationFor("in order to"));
        assertEquals("W EH1 L | N OW1 N", dict.pronunciationFor("well-known").orElseThrow().stressedPhones());
        assertEquals("K AH0 Z", dict.pronunciationFor("'cause").orElseThrow().stressedPhones()); // mục nguyên dạng là một từ
        assertEquals(Optional.empty(), dict.pronunciationFor("hello zzyzx"));
    }

    @Test
    void commentIsIgnored() {
        assertEquals(Optional.of("AO L B AO R G"), dict.phonesFor("Aalborg"));
    }

    @Test
    void anyMissingWordOrNoWordGivesEmpty() {
        assertEquals(Optional.empty(), dict.phonesFor("hello zzyzx"));
        assertEquals(Optional.empty(), dict.phonesFor(" - ! "));
        assertEquals(Optional.empty(), dict.phonesFor((String) null));
        assertEquals(Optional.empty(), dict.phonesFor("students'")); // students không có trong mẫu
    }

    @Test
    void batchReadsTheFileOnceAndKeepsOnlyFoundPhrases() {
        Map<String, String> out = dict.phonesFor(List.of("hello", "in order", "zzyzx", "to"));
        assertEquals(Map.of("hello", "HH AH L OW", "in order", "IH N AO R D ER", "to", "T UW"), out);
        assertEquals(1, opened.get());
    }

    @Test
    void wordsTokenizer() {
        assertEquals(List.of("in", "order", "to"), CmuDict.words("In order-to,"));
        assertEquals(List.of("don't", "students"), CmuDict.words("don't students'"));
        assertEquals(List.of(), CmuDict.words("  "));
    }

    @Test
    void bundledDictionaryHasCommonWords() {
        var real = CmuDict.classpath();
        assertEquals(Map.of("hello", "HH AH L OW", "secret-term", "S IY K R AH T T ER M"),
                real.phonesFor(Set.of("hello", "secret-term")));
    }

    @Test
    void normaliseUppercasesStripsStressAndCollapsesSpaces() {
        assertEquals(Optional.of("HH AH L OW"), ArpabetPhones.normalise("  hh   ah0 l\tow1 "));
        assertEquals(Optional.of("ZH NG"), ArpabetPhones.normalise("zh ng2"));
    }

    @Test
    void normaliseRejectsUnknownPhonesEmptyAndTooLong() {
        assertFalse(ArpabetPhones.normalise("HH XX").isPresent());
        assertFalse(ArpabetPhones.normalise("AH 0").isPresent());
        assertFalse(ArpabetPhones.normalise("AH3").isPresent());
        assertFalse(ArpabetPhones.normalise("h-e-l-l-o").isPresent());
        assertFalse(ArpabetPhones.normalise("   ").isPresent());
        assertFalse(ArpabetPhones.normalise(null).isPresent());
        assertTrue(ArpabetPhones.normalise("AH ".repeat(60)).isPresent());
        assertFalse(ArpabetPhones.normalise("AH ".repeat(61)).isPresent());
        assertEquals(39, ArpabetPhones.PHONES.size());
    }
}
