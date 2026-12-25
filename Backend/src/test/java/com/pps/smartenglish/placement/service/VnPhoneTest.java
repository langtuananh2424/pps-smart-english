package com.pps.smartenglish.placement.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class VnPhoneTest {

    @Test
    void normalizesMobileNumbers() {
        for (String raw : List.of("0912345678", "+84912345678", "84912345678", " +84 91.234-56 78 ", "(091) 234 5678")) {
            assertEquals(Optional.of("0912345678"), VnPhone.normalize(raw), raw);
        }
        for (String prefix : List.of("03", "05", "07", "08", "09")) {
            assertEquals(Optional.of(prefix + "12345678"), VnPhone.normalize(prefix + "12345678"));
        }
        assertEquals(Optional.of("0841234567"), VnPhone.normalize("0841234567"));
    }

    @Test
    void rejectsOthers() {
        for (String raw : List.of("", "0212345678", "0612345678", "091234567", "09123456789", "+85912345678", "0912a45678", "912345678")) {
            assertEquals(Optional.empty(), VnPhone.normalize(raw), raw);
        }
        assertEquals(Optional.empty(), VnPhone.normalize(null));
    }

    @Test
    void masks() {
        assertEquals("090***4567", VnPhone.mask("0901234567"));
        assertNull(VnPhone.mask(null));
    }
}
