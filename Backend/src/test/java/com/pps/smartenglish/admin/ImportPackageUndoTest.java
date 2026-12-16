package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-205, D-209: thứ tự hoàn tác, nhóm cũ đã bị xóa, và nhập lại câu đã bị ẩn. */
class ImportPackageUndoTest extends ImportPackageSupport {

    private long importBatch(Account a, long bank, Object pkg) throws Exception {
        return body(confirmJson(a, bank, pkg).andExpect(status().isCreated())).get("batchId").asLong();
    }

    private ResultActions undo(Account a, long batch) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), a, null);
    }

    private void assertUndoBlocked(Account a, long batch) throws Exception {
        undo(a, batch).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("import_undo_order"));
        assertEquals("APPLIED", jdbc.queryForObject("select status from import_batches where id = ?", String.class, batch));
    }

    private String prompt(long q) {
        return jdbc.queryForObject("select prompt from questions where id = ?", String.class, q);
    }

    private boolean archived(long q) {
        return jdbc.queryForObject("select archived_at is not null from questions where id = ?", Boolean.class, q);
    }

    private static Map<String, Object> group(String key, String passage) {
        return m("key", key, "title", "Đoạn " + key, "passageHtml", "<p>" + passage + "</p>");
    }

    @Test
    void batchesTouchingTheSameQuestionAreUndoneNewestFirst() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long b1 = importBatch(admin, bank, pkgOf(choiceOne("Q1", "v1")));
        long q1 = questionId(bank, "Q1");
        long b2 = importBatch(admin, bank, pkgOf(choiceOne("Q1", "v2")));
        long b3 = importBatch(admin, bank, pkgOf(choiceOne("Q1", "v3")));

        assertUndoBlocked(admin, b1); // lô tạo câu
        assertUndoBlocked(admin, b2); // lô cập nhật câu
        assertEquals("v3", prompt(q1));

        undo(admin, b3).andExpect(status().isOk());
        assertEquals("v2", prompt(q1));
        undo(admin, b2).andExpect(status().isOk());
        assertEquals("v1", prompt(q1));
        undo(admin, b1).andExpect(status().isOk());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    @Test
    void groupsFollowTheSameOrderButUnrelatedBatchesDoNotBlock() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long b1 = importBatch(admin, bank, pkg(List.of(), List.of(group("G1", "v1")), List.of(choiceOne("Q1", "v1"))));
        long b2 = importBatch(admin, bank, pkg(List.of(), List.of(group("G1", "v2")), List.of()));
        long b3 = importBatch(admin, bank, pkgOf(choiceOne("Q2", "câu khác")));

        assertUndoBlocked(admin, b1);
        undo(admin, b2).andExpect(status().isOk()); // b3 mới hơn nhưng không chạm G1
        undo(admin, b1).andExpect(status().isOk());
        assertEquals("APPLIED", jdbc.queryForObject("select status from import_batches where id = ?", String.class, b3));
        assertEquals(List.of("Q2"), jdbc.queryForList("select external_key from questions where bank_id = ?", String.class, bank));
    }

    @Test
    void undoLeavesTheQuestionUngroupedWhenItsOldGroupIsGone() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        importBatch(admin, bank, pkg(List.of(), List.of(group("G1", "một"), group("G2", "hai")), List.of(in("G1", choiceOne("Q1", "v1")))));
        long q1 = questionId(bank, "Q1");
        long move = importBatch(admin, bank, pkg(List.of(), List.of(), List.of(in("G2", choiceOne("Q1", "v2")))));
        call(MockMvcRequestBuilders.delete(CMS + "/groups/" + groupId(bank, "G1")), admin, null).andExpect(status().isNoContent());

        undo(admin, move).andExpect(status().isOk()).andExpect(jsonPath("$.restored").value(1));
        assertEquals("v1", prompt(q1));
        assertEquals(1, count("select count(*) from questions where id = ? and group_id is null", q1));
    }

    @Test
    void reimportingTheSameContentShowsAHiddenQuestionAgain() throws Exception {
        var admin = admin();
        Bank bank = newBank(admin);
        var pkg = pkgOf(choiceOne("Q1", "v1"));
        long b1 = importBatch(admin, bank.id(), pkg);
        long q1 = questionId(bank.id(), "Q1");
        markUsed("student_answers", bank, q1);
        undo(admin, b1).andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(1));
        assertTrue(archived(q1));
        int choice = jdbc.queryForObject("select min(id) from question_choices where question_id = ?", Integer.class, q1);
        int version = jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, q1);

        JsonNode changed = body(previewJson(admin, bank.id(), pkgOf(choiceOne("Q1", "v2"))).andExpect(status().isOk()));
        assertFalse(row(changed, "Q1").get("valid").asBoolean(), "nội dung khác thì vẫn báo lỗi như câu đã có lượt làm");

        JsonNode same = body(previewJson(admin, bank.id(), pkg).andExpect(status().isOk()));
        assertEquals("UPDATE", row(same, "Q1").get("action").asText(), same::toString);
        assertTrue(archived(q1), "xem trước không ghi gì");

        long b2 = importBatch(admin, bank.id(), pkg);
        assertFalse(archived(q1));
        assertEquals(choice, jdbc.queryForObject("select min(id) from question_choices where question_id = ?", Integer.class, q1),
                "lựa chọn giữ id vì bài làm của học viên trỏ tới");
        assertEquals(version, jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, q1));

        undo(admin, b2).andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(1)).andExpect(jsonPath("$.keptUpdated").value(0));
        assertTrue(archived(q1), "hoàn tác lô đưa câu hiện lại thì câu ẩn như trước lô");
    }
}
