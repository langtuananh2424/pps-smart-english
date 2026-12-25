package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tester D-261: nhập hàng loạt với CARD, phiếu nhiều ô và đề đầu vào. */
class ImportCardLayoutTesterTest extends ImportPackageSupport {

    private Map<String, Object> group(String layout) throws Exception {
        return new HashMap<>(Map.of("key", "G", "title", "Nhóm", "layout", json.readTree(layout)));
    }

    private static Map<String, Object> formSlot(String key, String slot) {
        return new HashMap<>(Map.of("key", key, "group", "G", "type", "GAP_FILL", "variant", "FORM", "prompt", "p",
                "payload", Map.of("slot", slot, "mode", "TYPE"), "answerKey", Map.of("accepted", List.of("x"))));
    }

    /** Hồi quy: đề đầu vào vẫn không nhập hàng loạt được, báo lỗi rõ chứ không 500 (quy định có từ trước D-261). */
    @Test
    void placementBankStillRejectsPackagesWithLayouts() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        jdbc.update("update question_banks set purpose = 'PLACEMENT', topic_id = null, mode = 'EXAM', time_limit_sec = 600 where id = ?", bank);
        var pkg = pkg(List.of(), List.of(group("{\"kind\":\"CARD\",\"style\":\"AD\",\"html\":\"<p>a</p>\"}")), List.of(choiceOne("Q", "Câu")));
        previewJson(admin, bank, pkg).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.bank").exists());
        confirmJson(admin, bank, pkg).andExpect(status().isBadRequest());
    }

    @Test
    void cardIsSanitizedOnImport() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var card = group("{\"kind\":\"CARD\",\"style\":\"AD\",\"title\":\"Sale\",\"html\":\"<p>Ok<a href='javascript:alert(1)'>x</a><svg onload=alert(1)></svg></p>\"}");
        var q = choiceOne("Q", "Câu");
        q.put("group", "G");
        var pkg = pkg(List.of(), List.of(card), List.of(q));
        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertEquals(0, preview.get("invalid").asInt(), preview::toString);
        confirmJson(admin, bank, pkg).andExpect(status().isCreated());
        String saved = jdbc.queryForObject("select layout::text from question_groups where bank_id = ?", String.class, bank);
        assertEquals("AD", json.readTree(saved).get("style").asText());
        assertFalse(saved.contains("javascript") || saved.contains("svg") || saved.contains("onload"), saved);
    }

    @Test
    void unknownCardStyleMakesTheGroupInvalid() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var q = choiceOne("Q", "Câu");
        q.put("group", "G");
        JsonNode preview = body(previewJson(admin, bank, pkg(List.of(), List.of(group("{\"kind\":\"CARD\",\"style\":\"ad\",\"html\":\"<p>a</p>\"}")), List.of(q)))
                .andExpect(status().isOk()));
        assertFalse(preview.get("invalid").asInt() == 0, preview::toString);
    }

    @Test
    void formRowWithTwoSlotsInValueImports() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var form = group("{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Price\",\"value\":\"max {a} incl {b}\"}]}");
        var pkg = pkg(List.of(), List.of(form), List.of(formSlot("A", "a"), formSlot("B", "b")));
        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertEquals(0, preview.get("invalid").asInt(), preview::toString);
        confirmJson(admin, bank, pkg).andExpect(status().isCreated());
    }
}
