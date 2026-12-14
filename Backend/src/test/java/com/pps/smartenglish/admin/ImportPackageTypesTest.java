package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** PR 7b (D-195, D-202, D-205): gói pps-bank/1 nhập được đủ 11 kiểu chuẩn, xem trước không ghi gì, khóa bắt buộc với JSON. */
class ImportPackageTypesTest extends ImportPackageSupport {

    private static final List<String> TYPES = List.of("CHOICE_ONE", "CHOICE_MANY", "TRUE_FALSE", "GAP_FILL", "MATCH", "ORDER", "FIX_ERROR",
            "REWRITE", "WRITING", "SPEAKING", "PICK_IN_TEXT");

    @Test
    void everyImportableStandardTypeIsCreatedWithItsKey() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkg(List.of(), List.of(), oneOfEachType());

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertEquals(11, preview.get("valid").asInt(), preview::toString);
        assertEquals(11, preview.get("created").asInt());
        for (JsonNode r : preview.get("rows")) {
            assertEquals("CREATE", r.get("action").asText());
            assertEquals("QUESTION", r.get("kind").asText());
        }

        JsonNode result = body(confirmJson(admin, bank, pkg).andExpect(status().isCreated()));
        assertEquals(11, result.get("created").asInt());
        assertEquals(0, result.get("updated").asInt());
        long batch = result.get("batchId").asLong();
        for (int i = 0; i < TYPES.size(); i++) {
            String key = "K" + (i + 1);
            assertEquals(TYPES.get(i), jdbc.queryForObject("select type from questions where bank_id = ? and external_key = ?", String.class, bank, key));
            assertEquals(batch, jdbc.queryForObject("select import_batch_id from questions where id = ?", Long.class, questionId(bank, key)));
        }
        assertEquals(2, count("select count(*) from question_choices where question_id = ?", questionId(bank, "K1")));
        assertEquals(3, count("select count(*) from question_choices where question_id = ? ", questionId(bank, "K2")));
        assertEquals(2, count("select count(*) from question_choices where question_id = ? and is_correct", questionId(bank, "K2")));
        assertEquals("TF", jdbc.queryForObject("select variant from questions where id = ?", String.class, questionId(bank, "K3")));
        assertEquals(1, count("select count(*) from import_batches where id = ? and source = 'JSON' and question_count = 11 and updated_count = 0", batch));
        assertEquals(1, count("select count(*) from audit_logs where action = 'IMPORT' and target_type = 'IMPORT_BATCH' and target_id = ?",
                String.valueOf(batch)));
    }

    @Test
    void speakingReflexIsNotImportableFromFile() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var reflex = m("key", "R1", "type", "SPEAKING_REFLEX", "prompt", "Phản xạ", "payload", m("prompt", "Say hello", "answerSeconds", 5));

        JsonNode r = row(body(previewJson(admin, bank, pkgOf(reflex)).andExpect(status().isOk())), "R1");
        assertFalse(r.get("valid").asBoolean());
        assertTrue(r.get("errors").toString().contains("Bộ phản xạ nói soạn trong CMS"), r::toString);
        confirmJson(admin, bank, pkgOf(reflex)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_has_errors"));
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    /** bulk-import-spec mục 7 bước 2 và mục 11 lỗi b: xem trước không ghi gì, kể cả dấu vân tay của câu cũ. */
    @Test
    void previewWritesNothingToTheDatabase() throws Exception {
        var admin = admin();
        var b = newBank(admin);
        long bank = b.id();
        // câu soạn tay chưa có dấu vân tay, cùng đề với câu sắp nhập: xem trước phải báo trùng mà không điền prompt_hash
        var manual = choiceOne(null, "Câu cũ trùng đề");
        manual.remove("key");
        long old = body(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, manual)
                .andExpect(status().isCreated())).get("id").asLong();
        jdbc.update("update questions set prompt_hash = null where id = ?", old);
        confirmJson(admin, bank, pkgOf(choiceOne("U1", "Bản gốc"))).andExpect(status().isCreated());
        long keyed = questionId(bank, "U1");
        int version = jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, keyed);
        Map<String, Long> before = snapshot();

        var changed = choiceOne("U1", "Bản sửa");
        changed.put("choices", List.of(m("label", "A", "content", "a", "isCorrect", false), m("label", "B", "content", "b", "isCorrect", true)));
        var pkg = pkg(List.of(m("key", "P1", "title", "Part 1")), List.of(m("key", "G1", "part", "P1", "title", "Nhóm")),
                List.of(choiceOne("N1", "Câu cũ trùng đề"), changed, m("key", "N2", "group", "G1", "type", "CHOICE_ONE", "prompt", "Trong nhóm",
                        "choices", List.of(m("label", "A", "content", "x", "isCorrect", true), m("label", "B", "content", "y", "isCorrect", false)))));
        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));

        assertEquals("BANK", row(preview, "N1").get("duplicates").get(0).get("scope").asText(), preview::toString);
        assertEquals("UPDATE", row(preview, "U1").get("action").asText());
        assertEquals("CREATE", row(preview, "G1").get("action").asText());
        assertEquals(before, snapshot());
        assertNull(jdbc.queryForObject("select prompt_hash from questions where id = ?", String.class, old));
        assertEquals("Bản gốc", jdbc.queryForObject("select prompt from questions where id = ?", String.class, keyed));
        assertEquals(version, jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, keyed));
    }

    @Test
    void jsonRequiresValidUniqueKeys() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var noKey = choiceOne(null, "Không khóa");
        noKey.remove("key");
        var badKey = choiceOne("có dấu", "Khóa sai ký tự");
        var tooLong = choiceOne("K".repeat(65), "Khóa quá dài");
        var pkg = pkg(List.of(), List.of(), List.of(noKey, choiceOne("D1", "Một"), choiceOne("D1", "Hai"), badKey, tooLong));

        JsonNode rows = body(previewJson(admin, bank, pkg).andExpect(status().isOk())).get("rows");
        assertTrue(rows.get(0).get("errors").toString().contains("Bắt buộc có khóa"), rows::toString);
        assertTrue(rows.get(1).get("valid").asBoolean());
        assertTrue(rows.get(2).get("errors").toString().contains("Khóa trùng với questions[1]"), rows::toString);
        assertTrue(rows.get(3).get("errors").toString().contains("Khóa chỉ gồm"), rows::toString);
        assertTrue(rows.get(4).get("errors").toString().contains("Khóa chỉ gồm"), rows::toString);
    }

    /** Phần và Nhóm cũng phải có khóa, và khóa duy nhất theo loại trong gói. */
    @Test
    void partAndGroupKeysAreCheckedToo() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkg(List.of(m("title", "Phần thiếu khóa"), m("key", "S1", "title", "A")), List.of(m("key", "S1", "title", "Trùng khóa Phần")),
                List.of(choiceOne("Q1", "x")));

        JsonNode rows = body(previewJson(admin, bank, pkg).andExpect(status().isOk())).get("rows");
        assertTrue(rows.get(0).get("errors").toString().contains("Bắt buộc có khóa"), rows::toString);
        assertTrue(rows.get(1).get("valid").asBoolean(), rows::toString);
        assertTrue(rows.get(2).get("errors").toString().contains("Khóa trùng với parts[1]"), rows::toString);
    }

    /** Dán nhanh vẫn đi qua gói chuẩn: không cần khóa, luôn Tạo. */
    @Test
    void pasteStillCreatesQuestionsWithoutKeys() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String text = "# Trắc nghiệm một đáp án\nQ: Thủ đô của Pháp?\n*A) Paris\nB) Lyon\n";
        var res = send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(CMS + "/banks/" + bank + "/imports/preview")
                .param("text", text), admin.accessToken()).andExpect(status().isOk());
        JsonNode preview = body(res);
        assertEquals(1, preview.get("valid").asInt(), preview::toString);
        JsonNode q = preview.get("rows").get(0).get("question");
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(m("line", 1, "question", json.convertValue(q, Map.class)));
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "PASTE", "rows", rows)).andExpect(status().isCreated());
        assertEquals(1, count("select count(*) from questions where bank_id = ? and external_key is null", bank));
    }

    private Map<String, Long> snapshot() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (String t : List.of("questions", "question_choices", "question_groups", "question_grammar_tags", "question_media", "import_batches",
                "import_batch_snapshots", "audit_logs")) {
            out.put(t, countRows(t));
        }
        out.put("hashed", jdbc.queryForObject("select count(*) from questions where prompt_hash is not null", Long.class));
        return out;
    }
}
