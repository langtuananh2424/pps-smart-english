package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** PR 7b (D-205): nhập lại theo khóa cập nhật câu/nhóm, chặn câu đã có lượt làm trên đủ 8 bảng, hoàn tác khôi phục bản trước lô. */
class ImportPackageReimportTest extends ImportPackageSupport {

    private static final String USED = "Câu đã có học viên làm, sửa trong CMS";
    private static final String GROUP_USED = "Nhóm có câu đã có học viên làm: không đổi bài đọc, audio, bố cục, video";

    static List<String> usageTables() {
        return USAGE_TABLES;
    }

    /** Câu một đáp án với đáp án đúng là correct (A hoặc B). */
    private static Map<String, Object> choice(String key, String prompt, String correct) {
        return m("key", key, "type", "CHOICE_ONE", "prompt", prompt, "choices", List.of(
                m("label", "A", "content", "a", "isCorrect", "A".equals(correct)), m("label", "B", "content", "b", "isCorrect", "B".equals(correct))));
    }

    private static Map<String, Object> passageGroup(String key, String passage) {
        return m("key", key, "title", "Đoạn " + key, "passageHtml", "<p>" + passage + "</p>");
    }

    private int answerVersion(long q) {
        return jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, q);
    }

    private String prompt(long q) {
        return jdbc.queryForObject("select prompt from questions where id = ?", String.class, q);
    }

    private String correctLabel(long q) {
        return jdbc.queryForObject("select label from question_choices where question_id = ? and is_correct", String.class, q);
    }

    private String passage(long g) {
        return jdbc.queryForObject("select passage_html from question_groups where id = ?", String.class, g);
    }

    private ResultActions undo(Account a, long batch) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), a, null);
    }

    @Test
    void reimportUpdatesChangedQuestionsAndBumpsAnswerVersionOnlyForGrading() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        body(confirmJson(admin, bank, pkgOf(choice("Q1", "Câu một", "A"), choice("Q2", "Câu hai", "A"), choice("Q3", "Câu ba", "A")))
                .andExpect(status().isCreated()));
        long q1 = questionId(bank, "Q1");
        long q2 = questionId(bank, "Q2");
        int v1 = answerVersion(q1);
        int v2 = answerVersion(q2);

        var next = pkgOf(choice("Q1", "Câu một", "B"), choice("Q2", "Câu hai đã sửa chữ", "A"), choice("Q3", "Câu ba", "A"),
                choice("Q4", "Câu bốn", "A"));
        JsonNode preview = body(previewJson(admin, bank, next).andExpect(status().isOk()));
        assertEquals("UPDATE", row(preview, "Q1").get("action").asText(), preview::toString);
        assertEquals("UPDATE", row(preview, "Q2").get("action").asText());
        assertEquals("SKIP", row(preview, "Q3").get("action").asText());
        assertEquals("CREATE", row(preview, "Q4").get("action").asText());
        assertEquals(1, preview.get("created").asInt());
        assertEquals(2, preview.get("updated").asInt());
        assertEquals(1, preview.get("skipped").asInt());

        JsonNode result = body(confirmJson(admin, bank, next).andExpect(status().isCreated()));
        assertEquals(1, result.get("created").asInt());
        assertEquals(2, result.get("updated").asInt());
        assertEquals(1, result.get("unchanged").asInt());
        long batch = result.get("batchId").asLong();
        assertEquals("B", correctLabel(q1));
        assertEquals(v1 + 1, answerVersion(q1), "đổi đáp án đúng phải tăng answer_version");
        assertEquals("Câu hai đã sửa chữ", prompt(q2));
        assertEquals(v2, answerVersion(q2), "chỉ sửa chữ đề không tăng answer_version");
        assertEquals(q1, questionId(bank, "Q1"), "cập nhật tại chỗ, không tạo câu mới");
        assertEquals(4, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
        assertEquals(3, jdbc.queryForObject("select question_count from import_batches where id = ?", Integer.class, batch));
        assertEquals(2, jdbc.queryForObject("select updated_count from import_batches where id = ?", Integer.class, batch));
        assertEquals(2, jdbc.queryForObject("select count(*) from import_batch_snapshots where batch_id = ? and entity = 'QUESTION'",
                Integer.class, batch));

        confirmJson(admin, bank, next).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_empty"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.containsString("Không có gì thay đổi")));
    }

    @Test
    void unusedQuestionMayChangeTypeOnReimport() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkgOf(choice("Q1", "Trời xanh?", "A"))).andExpect(status().isCreated());
        long q1 = questionId(bank, "Q1");
        var tf = m("key", "Q1", "type", "TRUE_FALSE", "variant", "TF", "prompt", "Trời xanh.", "answerKey", m("value", "TRUE"));
        JsonNode result = body(confirmJson(admin, bank, pkgOf(tf)).andExpect(status().isCreated()));
        assertEquals(1, result.get("updated").asInt());
        assertEquals("TRUE_FALSE", jdbc.queryForObject("select type from questions where id = ?", String.class, q1));
        assertEquals(0, jdbc.queryForObject("select count(*) from question_choices where question_id = ?", Integer.class, q1));
    }

    @ParameterizedTest
    @MethodSource("usageTables")
    void changedQuestionWithLearnerDataIsBlocked(String table) throws Exception {
        var admin = admin();
        Bank bank = newBank(admin);
        confirmJson(admin, bank.id(), pkgOf(choice("Q1", "Câu một", "A"), choice("Q2", "Câu hai", "A"))).andExpect(status().isCreated());
        long q1 = questionId(bank.id(), "Q1");
        markUsed(table, bank, q1);

        var changed = pkgOf(choice("Q1", "Câu một", "B"), choice("Q2", "Câu hai", "B"));
        JsonNode preview = body(previewJson(admin, bank.id(), changed).andExpect(status().isOk()));
        assertTrue(messages(row(preview, "Q1")).contains(USED), () -> table + ": " + preview);
        assertEquals("UPDATE", row(preview, "Q2").get("action").asText(), preview::toString);

        confirmJson(admin, bank.id(), changed).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_has_errors"));
        JsonNode result = body(confirmJson(admin, bank.id(), changed, "SKIP_INVALID", null).andExpect(status().isCreated()));
        assertEquals(1, result.get("updated").asInt());
        assertEquals("A", correctLabel(q1), table + ": câu đã có lượt làm không được đổi");
        assertEquals("B", correctLabel(questionId(bank.id(), "Q2")));

        // không đổi gì thì vẫn bỏ qua bình thường, không báo lỗi
        JsonNode same = body(previewJson(admin, bank.id(), pkgOf(choice("Q1", "Câu một", "A"))).andExpect(status().isOk()));
        assertEquals("SKIP", row(same, "Q1").get("action").asText(), same::toString);
        assertTrue(row(same, "Q1").get("valid").asBoolean());
    }

    @Test
    void groupWithUsedQuestionKeepsItsLearnerContent() throws Exception {
        var admin = admin();
        Bank bank = newBank(admin);
        confirmJson(admin, bank.id(), pkg(List.of(), List.of(passageGroup("G1", "Bản gốc")), List.of(in("G1", choice("Q1", "Câu một", "A")))))
                .andExpect(status().isCreated());
        long g1 = groupId(bank.id(), "G1");
        markUsed("student_answers", bank, questionId(bank.id(), "Q1"));

        var changed = pkg(List.of(), List.of(passageGroup("G1", "Bản sửa")), List.of(in("G1", choice("Q1", "Câu một", "A"))));
        JsonNode preview = body(previewJson(admin, bank.id(), changed).andExpect(status().isOk()));
        assertTrue(messages(row(preview, "G1")).contains(GROUP_USED), preview::toString);
        confirmJson(admin, bank.id(), changed).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_has_errors"));
        assertEquals("<p>Bản gốc</p>", passage(g1));
    }

    @Test
    void undoRestoresUpdatesAndRemovesWhatTheBatchCreated() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkg(List.of(), List.of(passageGroup("G1", "Bản gốc")),
                List.of(choice("Q1", "Câu một", "A"), in("G1", choice("Q2", "Câu hai", "A"))))).andExpect(status().isCreated());
        long q1 = questionId(bank, "Q1");
        long q2 = questionId(bank, "Q2");
        long g1 = groupId(bank, "G1");
        int v1 = answerVersion(q1);

        var next = pkg(List.of(), List.of(passageGroup("G1", "Bản sửa"), passageGroup("G2", "Nhóm mới")),
                List.of(choice("Q1", "Câu một sửa", "B"), in("G1", choice("Q2", "Câu hai", "A")), choice("Q3", "Câu mới", "A"),
                        in("G2", choice("Q4", "Câu trong nhóm mới", "A"))));
        JsonNode result = body(confirmJson(admin, bank, next).andExpect(status().isCreated()));
        long batch = result.get("batchId").asLong();
        assertEquals("B", correctLabel(q1));
        assertEquals("<p>Bản sửa</p>", passage(g1));
        assertEquals(1, jdbc.queryForObject("select count(*) from import_batch_snapshots where batch_id = ? and entity = 'GROUP'",
                Integer.class, batch));

        JsonNode undone = body(undo(admin, batch).andExpect(status().isOk()));
        assertEquals(2, undone.get("deleted").asInt(), undone::toString);
        assertEquals(0, undone.get("archived").asInt());
        assertEquals(1, undone.get("restored").asInt());
        assertEquals(0, undone.get("keptUpdated").asInt());
        assertEquals("Câu một", prompt(q1));
        assertEquals("A", correctLabel(q1));
        assertEquals(v1, answerVersion(q1));
        assertEquals("<p>Bản gốc</p>", passage(g1));
        assertEquals(g1, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, q2));
        assertEquals(List.of("Q1", "Q2"), jdbc.queryForList("select external_key from questions where bank_id = ? order by external_key",
                String.class, bank));
        assertEquals(List.of("G1"), jdbc.queryForList("select external_key from question_groups where bank_id = ?", String.class, bank));
        assertEquals("UNDONE", jdbc.queryForObject("select status from import_batches where id = ?", String.class, batch));

        undo(admin, batch).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("import_already_undone"));

        // sau hoàn tác, nhập lại đúng gói đó lại cập nhật được như lần đầu
        JsonNode again = body(previewJson(admin, bank, next).andExpect(status().isOk()));
        assertEquals("UPDATE", row(again, "Q1").get("action").asText(), again::toString);
        assertEquals("CREATE", row(again, "Q3").get("action").asText());
    }

    @Test
    void undoKeepsTheImportedVersionOnceLearnersUsedIt() throws Exception {
        var admin = admin();
        Bank bank = newBank(admin);
        confirmJson(admin, bank.id(), pkgOf(choice("Q1", "Câu một", "A"))).andExpect(status().isCreated());
        long q1 = questionId(bank.id(), "Q1");
        JsonNode result = body(confirmJson(admin, bank.id(), pkgOf(choice("Q1", "Câu một", "B"), choice("Q2", "Câu mới", "A")))
                .andExpect(status().isCreated()));
        long q2 = questionId(bank.id(), "Q2");
        markUsed("student_answers", bank, q1);
        markUsed("writing_sessions", bank, q2);

        JsonNode undone = body(undo(admin, result.get("batchId").asLong()).andExpect(status().isOk()));
        assertEquals(1, undone.get("keptUpdated").asInt(), undone::toString);
        assertEquals(0, undone.get("restored").asInt());
        assertEquals(1, undone.get("archived").asInt());
        assertEquals(0, undone.get("deleted").asInt());
        assertEquals("B", correctLabel(q1), "câu đã có học viên làm giữ bản đã nhập");
        assertNotNull(jdbc.queryForObject("select archived_at from questions where id = ?", java.sql.Timestamp.class, q2));
        assertNull(jdbc.queryForObject("select archived_at from questions where id = ?", java.sql.Timestamp.class, q1));
    }

    @Test
    void historyListsUpdatedCount() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkgOf(choice("Q1", "Câu một", "A"))).andExpect(status().isCreated());
        confirmJson(admin, bank, pkgOf(choice("Q1", "Câu một", "B"), choice("Q2", "Mới", "A"))).andExpect(status().isCreated());
        JsonNode history = body(call(MockMvcRequestBuilders.get(CMS + "/banks/" + bank + "/imports"), admin, null).andExpect(status().isOk()));
        JsonNode latest = history.get(0);
        assertEquals(2, latest.get("questionCount").asInt(), history::toString);
        assertEquals(1, latest.get("updatedCount").asInt());
        assertEquals("JSON", latest.get("source").asText());
        assertFalse(history.get(1).get("updatedCount").asInt() > 0);
    }
}
