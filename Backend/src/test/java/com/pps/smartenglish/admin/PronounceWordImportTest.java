package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-240: gói JSON nhập câu Đọc to từ: chuỗi âm trống thì tra CMUdict, từ không có trong từ điển thì báo lỗi đúng dòng; nhập lại là bỏ qua. */
class PronounceWordImportTest extends ImportPackageSupport {

    @Test
    void jsonPackageFillsPhonesAndReportsUnknownWords() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var known = m("key", "W1", "type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", m("word", "comfortable"));
        var manual = m("key", "W2", "type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", m("word", "schedule", "phones", "s k ɛ dʒ ʊ l"));
        var unknown = m("key", "W3", "type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", m("word", "zzqxw"));

        JsonNode preview = body(previewJson(admin, bank, pkg(List.of(), List.of(), List.of(known, manual, unknown))).andExpect(status().isOk()));
        assertTrue(row(preview, "W1").get("valid").asBoolean(), preview::toString);
        assertTrue(row(preview, "W2").get("valid").asBoolean(), preview::toString);
        assertFalse(row(preview, "W3").get("valid").asBoolean());
        assertTrue(row(preview, "W3").get("errors").toString().contains("payload.phones"), preview::toString);

        var ok = pkg(List.of(), List.of(), List.of(known, manual));
        confirmJson(admin, bank, ok).andExpect(status().isCreated());
        assertEquals("k ʌ m f t ə b əl", jdbc.queryForObject("select payload->>'phones' from questions where id = ?", String.class, questionId(bank, "W1")));
        assertEquals("s k ɛ dʒ ʊ l", jdbc.queryForObject("select payload->>'phones' from questions where id = ?", String.class, questionId(bank, "W2")));

        JsonNode again = body(previewJson(admin, bank, ok).andExpect(status().isOk()));
        assertEquals(0, again.get("created").asInt(), again::toString);
        assertEquals(0, again.get("updated").asInt(), again::toString);
    }
}
