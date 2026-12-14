package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** PR 7b (D-195): Phần/Nhóm trong gói, liên kết khóa, bố cục IELTS, lỗi nhóm kéo theo câu con và SKIP_INVALID. */
class ImportPackageLayoutTest extends ImportPackageSupport {

    private static final String TABLE = "{\"kind\":\"TABLE\",\"title\":\"Dam facts\",\"header\":[\"Item\",\"Detail\"],"
            + "\"rows\":[[\"Built in\",\"{q1}\"],[\"Height\",\"{q2} metres\"]]}";

    private static Map<String, Object> part(String key, String title) {
        return m("key", key, "title", title);
    }

    /** Nhóm rời có bài đọc; nhóm con của Phần thì không (nội dung chung đặt ở Phần). */
    private static Map<String, Object> group(String key, String part, String title) {
        return part == null ? m("key", key, "title", title, "passageHtml", "<p>Bài đọc " + key + "</p>") : m("key", key, "title", title, "part", part);
    }

    private static Map<String, Object> slot(String key, String group, String slot, String answer) {
        return m("key", key, "group", group, "type", "GAP_FILL", "variant", "TABLE", "prompt", "p",
                "payload", m("slot", slot, "mode", "TYPE"), "answerKey", m("accepted", List.of(answer)));
    }

    private Bank ieltsBank(Account a) throws Exception {
        Bank b = newBank(a);
        jdbc.update("update courses set is_ielts = true where id = ?", b.course());
        return b;
    }

    @Test
    void partsGroupsAndQuestionsAreLinkedByKey() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkg(List.of(part("P1", "Part 1")), List.of(group("G1", "P1", "Đoạn 1"), group("G2", null, "Đoạn rời")),
                List.of(in("G1", choiceOne("Q1", "Câu trong nhóm con")), in("P1", choiceOne("Q2", "Câu trong Phần")),
                        in("G2", choiceOne("Q3", "Câu nhóm rời")), choiceOne("Q4", "Câu không nhóm")));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertEquals(0, preview.get("invalid").asInt(), preview::toString);
        assertEquals("PART", row(preview, "P1").get("kind").asText());
        assertEquals("GROUP", row(preview, "G1").get("kind").asText());
        assertEquals("CREATE", row(preview, "G2").get("action").asText());
        assertEquals("parts[0]", row(preview, "P1").get("ref").asText());
        assertEquals("groups[1]", row(preview, "G2").get("ref").asText());

        JsonNode result = body(confirmJson(admin, bank, pkg).andExpect(status().isCreated()));
        assertEquals(4, result.get("created").asInt());
        long batch = result.get("batchId").asLong();
        long p1 = groupId(bank, "P1");
        long g1 = groupId(bank, "G1");
        long g2 = groupId(bank, "G2");
        assertNull(jdbc.queryForObject("select part_id from question_groups where id = ?", Long.class, p1));
        assertEquals(p1, jdbc.queryForObject("select part_id from question_groups where id = ?", Long.class, g1));
        assertNull(jdbc.queryForObject("select part_id from question_groups where id = ?", Long.class, g2));
        assertEquals(3, jdbc.queryForObject("select count(*) from question_groups where import_batch_id = ?", Integer.class, batch));
        assertEquals(g1, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, questionId(bank, "Q1")));
        assertEquals(p1, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, questionId(bank, "Q2")));
        assertEquals(g2, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, questionId(bank, "Q3")));
        assertNull(jdbc.queryForObject("select group_id from questions where id = ?", Long.class, questionId(bank, "Q4")));
        assertEquals("<p>Bài đọc G2</p>", jdbc.queryForObject("select passage_html from question_groups where id = ?", String.class, g2));
    }

    @Test
    void layoutReferenceErrorsAreReportedPerRow() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        Map<String, Object> nestedPart = part("P2", "Phần lồng");
        nestedPart.put("part", "P1");
        var pkg = pkg(List.of(part("P1", "Part 1"), nestedPart),
                List.of(group("G1", "P1", "Đoạn 1"), group("G2", "G1", "Nhóm cháu"), group("G3", "PX", "Trỏ Phần không có")),
                List.of(in("GX", choiceOne("Q1", "Trỏ nhóm không có")), in("G1", choiceOne("Q2", "Hợp lệ"))));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(messages(row(preview, "P2")).contains("Phần không nằm trong Phần khác"), preview::toString);
        assertTrue(messages(row(preview, "G2")).contains("Chỉ một cấp"), preview::toString);
        assertTrue(messages(row(preview, "G3")).contains("Không tìm thấy Phần có khóa PX"), preview::toString);
        assertTrue(messages(row(preview, "Q1")).contains("Không tìm thấy nhóm có khóa GX"), preview::toString);
        assertTrue(row(preview, "Q2").get("valid").asBoolean(), preview::toString);
        assertTrue(row(preview, "G1").get("valid").asBoolean(), preview::toString);
    }

    @Test
    void ieltsTableSlotsAreCheckedAgainstTheGroupLayout() throws Exception {
        var admin = admin();
        Bank bank = ieltsBank(admin);
        Map<String, Object> table = group("T", null, "Dam");
        table.put("layout", json.readTree(TABLE));

        var good = pkg(List.of(), List.of(table), List.of(slot("S1", "T", "q1", "1990"), slot("S2", "T", "q2", "120")));
        JsonNode ok = body(previewJson(admin, bank.id(), good).andExpect(status().isOk()));
        assertEquals(0, ok.get("invalid").asInt(), ok::toString);

        var bad = pkg(List.of(), List.of(table), List.of(slot("S1", "T", "q1", "1990"), slot("S2", "T", "q1", "x"),
                slot("S3", "T", "q9", "x"), slot("S4", null, "q2", "x")));
        JsonNode preview = body(previewJson(admin, bank.id(), bad).andExpect(status().isOk()));
        assertTrue(row(preview, "S1").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "S2")).contains("đã có câu khác"), preview::toString);
        assertTrue(messages(row(preview, "S3")).contains("không có trong layout"), preview::toString);
        assertTrue(messages(row(preview, "S4")).contains("phải thuộc một nhóm"), preview::toString);

        body(confirmJson(admin, bank.id(), good).andExpect(status().isCreated()));
        long t = groupId(bank.id(), "T");
        assertEquals("TABLE", jdbc.queryForObject("select layout->>'kind' from question_groups where id = ?", String.class, t));
        assertEquals(2, jdbc.queryForObject("select count(*) from questions where group_id = ?", Integer.class, t));
    }

    @Test
    void ieltsLayoutTypesNeedAnIeltsCourse() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        Map<String, Object> table = group("T", null, "Dam");
        table.put("layout", json.readTree(TABLE));
        JsonNode preview = body(previewJson(admin, bank, pkg(List.of(), List.of(table), List.of(slot("S1", "T", "q1", "1990"))))
                .andExpect(status().isOk()));
        assertFalse(row(preview, "S1").get("valid").asBoolean(), preview::toString);
    }

    @Test
    void brokenGroupTakesItsChildrenWithItAndSkipInvalidKeepsTheRest() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        Map<String, Object> badPart = part("PB", "Phần hỏng");
        badPart.put("audio", "X1");
        Map<String, Object> badGroup = group("GB", null, "Nhóm hỏng");
        badGroup.put("audio", "M0");
        var pkg = pkg(List.of(badPart, part("P1", "Phần tốt")),
                List.of(group("GC", "PB", "Con của Phần hỏng"), badGroup, group("G1", "P1", "Nhóm tốt")),
                List.of(in("GB", choiceOne("Q1", "Thuộc nhóm hỏng")), in("GC", choiceOne("Q2", "Thuộc nhóm con của Phần hỏng")),
                        in("G1", choiceOne("Q3", "Hợp lệ")), choiceOne("Q4", "Hợp lệ không nhóm")));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(messages(row(preview, "PB")).contains("Mã media phải có dạng M{số}"), preview::toString);
        assertTrue(messages(row(preview, "GB")).contains("Mã media phải có dạng M{số}"), preview::toString);
        assertTrue(messages(row(preview, "GC")).contains("Phần PB có lỗi nên nhóm này bị bỏ"), preview::toString);
        assertTrue(messages(row(preview, "Q1")).contains("Nhóm GB có lỗi nên câu này bị bỏ"), preview::toString);
        assertTrue(messages(row(preview, "Q2")).contains("Nhóm GC có lỗi nên câu này bị bỏ"), preview::toString);
        assertEquals(5, preview.get("invalid").asInt(), preview::toString);

        long before = countRows("questions");
        confirmJson(admin, bank, pkg).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_has_errors"));
        assertEquals(before, countRows("questions"));
        assertEquals(0, jdbc.queryForObject("select count(*) from question_groups where bank_id = ?", Integer.class, bank));

        JsonNode result = body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        assertEquals(2, result.get("created").asInt(), result::toString);
        assertEquals(5, result.get("skipped").size(), result::toString);
        assertTrue(skippedRef(result, "questions[0]").toString().contains("Nhóm GB có lỗi"), result::toString);
        assertEquals(List.of("G1", "P1"), jdbc.queryForList(
                "select external_key from question_groups where bank_id = ? order by external_key", String.class, bank));
        assertEquals(List.of("Q3", "Q4"), jdbc.queryForList(
                "select external_key from questions where bank_id = ? order by external_key", String.class, bank));
    }

    @Test
    void groupTheUserSkipsMakesItsQuestionsSkippedToo() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkg(List.of(), List.of(group("G1", null, "Bỏ qua"), group("G2", null, "Giữ")),
                List.of(in("G1", choiceOne("Q1", "Con của nhóm bị bỏ")), in("G2", choiceOne("Q2", "Giữ"))));

        confirmJson(admin, bank, pkg, "ALL_OR_NOTHING", List.of("groups[0]")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_has_errors"));
        JsonNode result = body(confirmJson(admin, bank, pkg, "SKIP_INVALID", List.of("groups[0]")).andExpect(status().isCreated()));
        assertEquals(1, result.get("created").asInt(), result::toString);
        assertTrue(skippedRef(result, "questions[0]").toString().contains("Nhóm G1 bị bỏ qua"), result::toString);
        assertEquals(List.of("G2"), jdbc.queryForList("select external_key from question_groups where bank_id = ?", String.class, bank));

        // bỏ qua chính câu: không lỗi, không ghi
        var only = pkgOf(choiceOne("Q3", "Bỏ"), choiceOne("Q4", "Giữ"));
        JsonNode r2 = body(confirmJson(admin, bank, only, "ALL_OR_NOTHING", List.of("questions[0]")).andExpect(status().isCreated()));
        assertEquals(1, r2.get("created").asInt(), r2::toString);
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ? and external_key = 'Q3'", Integer.class, bank));
    }
}
