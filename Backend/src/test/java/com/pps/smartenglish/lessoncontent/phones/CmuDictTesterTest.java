package com.pps.smartenglish.lessoncontent.phones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Tester đợt FR-AI-05 (PR 199): biên của việc tra CMUdict thật và chuẩn hóa chuỗi âm Biên tập viên nhập. */
class CmuDictTesterTest {

    private static final CmuDict REAL = CmuDict.classpath();

    @Test
    void emptyPunctuationAndOverlongPhrasesHaveNoPhones() {
        assertEquals(Optional.empty(), REAL.phonesFor(""));
        assertEquals(Optional.empty(), REAL.phonesFor("…!?"));
        // 16 × hello = 64 âm > 60 (ArpabetPhones.MAX_PHONES), cụm vẫn ≤ 100 ký tự của CMS
        String overlong = "hello ".repeat(16).strip();
        assertEquals(Optional.empty(), REAL.phonesFor(overlong));
        assertEquals(Optional.of("HH AH L OW ".repeat(15).strip()), REAL.phonesFor("hello ".repeat(15).strip()));
    }

    @Test
    void curlyApostropheTabsAndCaseAreNormalised() {
        assertEquals(Optional.of("AH K L AA K"), REAL.phonesFor("O’Clock"));
        assertEquals(Optional.of("HH AH L OW W ER L D"), REAL.phonesFor("\tHELLO,\u00a0world."));
    }

    /**
     * CMUdict có sẵn mục "a.m." (EY EH M) và "'em" (AH M), nhưng bộ tách từ cắt ở dấu chấm và bỏ nháy đầu từ nên tra ra
     * "a" + "m" (AH EH M) và "em" (EH M): chuỗi âm đích sai, học viên bị chấm theo cách đọc sai mà không ai hay.
     */
    @Test
    void wordsThatCmuDictListsWithDotsOrALeadingApostropheUseTheirOwnEntry() {
        assertEquals(Optional.of("EY EH M"), REAL.phonesFor("a.m."));
        assertEquals(Optional.of("AH M"), REAL.phonesFor("'em"));
    }

    @Test
    void editorPhonesWithUnicodeLookalikesOrSeparatorsAreRejected() {
        // chữ có dấu, dấu phẩy, gạch chéo IPA, âm có hai số dấu nhấn: không lặng lẽ thành âm khác
        for (String bad : List.of("HH, AH", "/hɛloʊ/", "AH00", "AH-0", "ＡＨ", "AH\u0000", "<script>")) {
            assertFalse(ArpabetPhones.normalise(bad).isPresent(), bad);
        }
        // khoảng trắng thường hoặc xuống dòng giữa các âm vẫn hợp lệ
        assertEquals(Optional.of("K AE T"), ArpabetPhones.normalise("k\nae1\r\nt"));
        // 60 âm là biên trên (MAX_PHONES)
        String max = ("AH ".repeat(60)).strip();
        assertEquals(Optional.of(max), ArpabetPhones.normalise(max));
    }
}
