package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.lessoncontent.phones.PronunciationLexicon;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Tester D-240, tài nguyên khi nhập hàng loạt: từ điển phát âm đọc lại cả file (~3 MB mỗi file, D-242 đọc cả espeak và CMUdict) mỗi lần tra, nên cả gói chỉ được tra
 * từ điển một lượt (PayloadPreparers.prepareAll). Từ không có trong từ điển không được tra lại từng dòng ở bước kiểm câu
 * (CmsQuestionService.prepare gọi lại PayloadPreparers.prepare): 500 từ lạ là 500 lần đọc file cho mỗi lần xem trước và mỗi lần xác nhận.
 */
class PronounceWordLexiconReadsTesterTest extends ImportPackageSupport {

    @MockitoSpyBean PronunciationLexicon lexicon;

    private static Map<String, Object> word(String key, String word) {
        return m("key", key, "type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", m("word", word));
    }

    @Test
    void unknownWordsInAPackageDoNotTriggerOneDictionaryReadPerRow() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        List<Map<String, Object>> qs = new ArrayList<>();
        qs.add(word("K1", "cat"));
        qs.add(word("K2", "comfortable"));
        for (int i = 0; i < 5; i++) {
            qs.add(word("U" + i, "zzqxw" + (char) ('a' + i)));
        }
        clearInvocations(lexicon);

        JsonNode preview = body(previewJson(admin, bank, pkg(List.of(), List.of(), qs)).andExpect(status().isOk()));
        assertTrue(row(preview, "K1").get("valid").asBoolean(), preview::toString);
        assertFalse(row(preview, "U0").get("valid").asBoolean(), preview::toString);

        verify(lexicon, never()).pronunciationFor(anyString()); // đang lỗi: mỗi từ lạ tra lại một lần (5 lần đọc file)
        verify(lexicon, times(1)).pronunciationsFor(anyCollection());
    }
}
