package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester (FR-LMS-06, D-232, D-205): sau nhân bản, nhập/hoàn tác ở bộ gốc không đụng bản sao và ngược lại; bản sao xuất gói được. */
class SectionDuplicateImportTesterTest extends ImportPackageSupport {

    private long importBatch(Account a, long bank, Object pkg) throws Exception {
        return body(confirmJson(a, bank, pkg).andExpect(status().isCreated())).get("batchId").asLong();
    }

    private void undo(Account a, long batch) throws Exception {
        call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), a, null).andExpect(status().isOk());
    }

    private long duplicate(Account a, long bank) throws Exception {
        long topic = jdbc.queryForObject("select topic_id from question_banks where id = ?", Long.class, bank);
        long section = insert("topic_sections", m("topic_id", topic, "title", "Phần"));
        jdbc.update("update question_banks set section_id = ? where id = ?", section, bank);
        var res = body(call(MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/sections/" + section + "/duplicate"), a, m("version", 0))
                .andExpect(status().isCreated()));
        return res.at("/sections/1/items/0/id").asLong();
    }

    /** Mọi dòng nhóm, câu, lựa chọn của bộ (kể cả id, updated_at). */
    private String dump(long bank) {
        return jdbc.queryForObject("""
                select (select coalesce(string_agg(g::text, E'\\n' order by g.id), '') from question_groups g where g.bank_id = ?)
                    || (select coalesce(string_agg(q::text, E'\\n' order by q.id), '') from questions q where q.bank_id = ?)
                    || (select coalesce(string_agg(c::text, E'\\n' order by c.id), '') from question_choices c
                          join questions q on q.id = c.question_id where q.bank_id = ?)
                """, String.class, bank, bank, bank);
    }

    private String prompt(long bank, String key) {
        return jdbc.queryForObject("select prompt from questions where id = ?", String.class, questionId(bank, key));
    }

    private static Map<String, Object> group(String key, String passage) {
        return m("key", key, "title", "Đoạn " + key, "passageHtml", "<p>" + passage + "</p>");
    }

    @Test
    void importsAndUndoOnEitherBankLeaveTheOtherUntouched() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long b1 = importBatch(admin, bank, pkg(List.of(), List.of(group("G1", "v1")), List.of(in("G1", choiceOne("Q1", "v1")), choiceOne("Q2", "v1"))));
        long copy = duplicate(admin, bank);
        String copyBefore = dump(copy);

        assertEquals(0, count("select count(*) from import_batches where bank_id = ?", copy), "bản sao không mang lịch sử nhập của bộ gốc");
        long b2 = importBatch(admin, bank, pkg(List.of(), List.of(group("G1", "v2")), List.of(in("G1", choiceOne("Q1", "v2")), choiceOne("Q3", "mới"))));
        assertEquals(copyBefore, dump(copy));
        undo(admin, b2);
        assertEquals(copyBefore, dump(copy));
        undo(admin, b1);
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
        assertEquals(copyBefore, dump(copy), "hoàn tác lô tạo câu gốc không được xóa câu đã chép");

        // chiều ngược lại: nhập cùng khóa vào bản sao là cập nhật, hoàn tác đưa về đúng nội dung đã chép
        importBatch(admin, bank, pkgOf(choiceOne("Q1", "gốc")));
        String bankBefore = dump(bank);
        JsonNode preview = body(previewJson(admin, copy, pkgOf(choiceOne("Q1", "v9"))).andExpect(status().isOk()));
        assertEquals("UPDATE", row(preview, "Q1").get("action").asText(), preview::toString);
        long b3 = importBatch(admin, copy, pkgOf(choiceOne("Q1", "v9")));
        assertEquals("v9", prompt(copy, "Q1"));
        undo(admin, b3);
        assertEquals("v1", prompt(copy, "Q1"));
        assertEquals(bankBefore, dump(bank));
    }

    @Test
    void exportedCopyReimportsAsAllSkippedForEveryQuestionType() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String audio = mediaCode("AUDIO", "READY");
        String image = mediaCode("IMAGE", "READY");
        var qs = new ArrayList<>(oneOfEachType());
        in("G1", qs.get(0)).put("tags", List.of("RELATIVE_CLAUSE"));
        in("P1", qs.get(8));
        var withMedia = choiceOne("MED", "Nhìn sơ đồ");
        withMedia.put("media", List.of(m("media", image, "role", "DIAGRAM", "size", "LG", "alt", "Sơ đồ")));
        qs.add(withMedia);
        importBatch(admin, bank, pkg(List.of(m("key", "P1", "title", "Part 1", "passageHtml", "<p>Tom</p>", "audio", audio, "playLimit", 2)),
                List.of(m("key", "G1", "part", "P1", "title", "Questions 1-2")), qs));
        long copy = duplicate(admin, bank);

        byte[] file = send(MockMvcRequestBuilders.get(CMS + "/banks/" + copy + "/export.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode preview = body(previewRaw(admin, copy, file, "bo.xlsx").andExpect(status().isOk()));
        assertTrue(preview.get("rows").size() >= qs.size(), preview::toString);
        for (JsonNode r : preview.get("rows")) {
            assertEquals("SKIP", r.path("action").asText(), r::toString);
        }
    }
}
