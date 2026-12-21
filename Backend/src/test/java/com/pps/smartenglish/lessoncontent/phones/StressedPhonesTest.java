package com.pps.smartenglish.lessoncontent.phones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** D-241: chuỗi âm có dấu nhấn để hiển thị IPA luôn khớp chuỗi âm chấm điểm. */
class StressedPhonesTest {

    @Test
    void normaliseKeepsStressDigitsAndWordSeparators() {
        assertEquals(Optional.of("HH AH0 L OW1 | W ER1 L D"), StressedPhones.normalise("  hh ah0  l ow1 |  w er1 l d "));
        assertEquals(Optional.of("K AE T"), StressedPhones.normalise("k ae t"));
    }

    @Test
    void normaliseRejectsBadInput() {
        for (String bad : new String[] {"HH XX1", "AH3", "| HH AH0", "HH AH0 |", "HH | | AH", "AH ".repeat(61), " ", "AH-0"}) {
            assertFalse(StressedPhones.normalise(bad).isPresent(), bad);
        }
        assertFalse(StressedPhones.normalise(null).isPresent());
    }

    @Test
    void toPhonesDropsStressAndSeparators() {
        assertEquals(Optional.of("IH N AO R D ER T UW"), StressedPhones.toPhones("IH0 N | AO1 R D ER0 | T UW1"));
        assertEquals(Optional.of("HH AH L OW"), StressedPhones.join(List.of("HH AH0 L OW1")).flatMap(StressedPhones::toPhones));
    }

    @Test
    void resolvePrefersDictionaryThenTypedStressThenNothing() {
        var hello = new Pronunciation("HH AH L OW", "HH AH0 L OW1");
        assertEquals("HH AH0 L OW1", StressedPhones.resolve("HH AH L OW", hello, null));
        assertEquals("HH AH0 L OW1", StressedPhones.resolve("HH AH L OW", hello, "HH AH L OW"));
        assertEquals("HH EH0 L OW1", StressedPhones.resolve("HH EH L OW", hello, "hh eh0 l ow1"));
        assertNull(StressedPhones.resolve("HH EH L OW", hello, "HH EH L OW"), "gõ tay không số: không biết dấu nhấn");
        assertNull(StressedPhones.resolve("HH EH L OW", hello, "HH AH0 L OW1"), "số gõ tay không khớp phones");
        assertNull(StressedPhones.resolve(null, hello, null));
    }
}
