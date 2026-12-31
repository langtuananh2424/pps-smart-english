package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.exercise.service.AttemptTimeoutJob;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-EX-06, FR-ADM-02: câu bị xóa hoặc lưu trữ sau khi đã lưu nháp không được làm kẹt lượt. */
@Import(MutableClockConfig.class)
class AttemptDraftRemovedQuestionTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired MutableClock clock;
    @Autowired AttemptTimeoutJob timeoutJob;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private record Q(long id, long right) {}

    private record Started(long attempt, Account user, Q kept, Q removed, Instant base) {}

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Q question(long bank, int order) {
        long q = jdbc.queryForObject("insert into questions (bank_id, type, prompt, payload, answer_key, sort_order)"
                + " values (?, 'CHOICE_ONE', 'Đề', '{}', '{}', ?) returning id", Long.class, bank, order);
        long right = insert("question_choices", Map.of("question_id", q, "label", "B", "content", "Đúng", "is_correct", true));
        insert("question_choices", Map.of("question_id", q, "label", "A", "content", "Sai", "is_correct", false));
        return new Q(q, right);
    }

    private static Map<String, Object> answer(long questionId, long choiceId) {
        return Map.of("questionId", questionId, "answer", Map.of("choiceId", choiceId));
    }

    private ResultActions call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, Account u, Object body)
            throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, u.accessToken());
    }

    private ResultActions draft(Started s, Object... answers) throws Exception {
        return call(MockMvcRequestBuilders.put("/api/attempts/" + s.attempt() + "/draft"), s.user(), Map.of("answers", List.of(answers)));
    }

    private ResultActions submit(Started s, Object... answers) throws Exception {
        return call(MockMvcRequestBuilders.post("/api/attempts/" + s.attempt() + "/submit"), s.user(), Map.of("answers", List.of(answers)));
    }

    private ResultActions get(Started s, String suffix) throws Exception {
        return call(MockMvcRequestBuilders.get("/api/attempts/" + s.attempt() + suffix), s.user(), null);
    }

    /** Lượt có giờ 60 giây, đã lưu nháp đúng cả hai câu. */
    private Started start() throws Exception {
        long c = insert("courses", Map.of("slug", "rm-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED",
                "mode", "PRACTICE", "time_limit_sec", 60));
        var kept = question(bank, 1);
        var removed = question(bank, 2);
        var u = register(newEmail(), PASSWORD);
        Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        clock.set(base);
        var body = call(MockMvcRequestBuilders.post("/api/banks/" + bank + "/attempts"), u, Map.of())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var s = new Started(json.readTree(body).get("id").asLong(), u, kept, removed, base);
        draft(s, answer(kept.id(), kept.right()), answer(removed.id(), removed.right())).andExpect(status().isOk());
        return s;
    }

    private void deleteByCms(long questionId) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        call(MockMvcRequestBuilders.delete("/api/admin/cms/questions/" + questionId), login(u.email(), PASSWORD), null)
                .andExpect(status().is2xxSuccessful());
    }

    private void archive(long questionId) {
        jdbc.update("update questions set archived_at = CURRENT_TIMESTAMP where id = ?", questionId);
    }

    private void expectOnlyKeptGraded(Started s) throws Exception {
        get(s, "").andExpect(status().isOk()).andExpect(jsonPath("$.score").value(1)).andExpect(jsonPath("$.maxScore").value(1));
    }

    @Test
    void timeoutJobSubmitsAttemptWhoseDraftHasDeletedQuestion() throws Exception {
        var s = start();
        deleteByCms(s.removed().id());
        clock.set(s.base().plusSeconds(100));
        assertTrue(timeoutJob.tick() >= 1);
        expectOnlyKeptGraded(s);
    }

    @Test
    void studentSubmitsLateAfterQuestionDeleted() throws Exception {
        var s = start();
        deleteByCms(s.removed().id());
        clock.set(s.base().plusSeconds(100));
        submit(s).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(1)).andExpect(jsonPath("$.maxScore").value(1));
    }

    @Test
    void checkedThenArchivedQuestionIsDroppedFromDraftAndSubmit() throws Exception {
        var s = start();
        call(MockMvcRequestBuilders.post("/api/attempts/" + s.attempt() + "/questions/" + s.removed().id() + "/check"), s.user(),
                Map.of("answer", Map.of("choiceId", s.removed().right()))).andExpect(status().isOk());
        archive(s.removed().id());
        get(s, "/progress").andExpect(status().isOk()).andExpect(jsonPath("$.answers.length()").value(1))
                .andExpect(jsonPath("$.answers[0].questionId").value(s.kept().id()));
        clock.set(s.base().plusSeconds(100));
        assertTrue(timeoutJob.tick() >= 1);
        expectOnlyKeptGraded(s);
    }

    @Test
    void progressDropsDeletedQuestionButUnknownClientAnswerIsStillRejected() throws Exception {
        var s = start();
        deleteByCms(s.removed().id());
        get(s, "/progress").andExpect(status().isOk()).andExpect(jsonPath("$.answers.length()").value(1))
                .andExpect(jsonPath("$.answers[0].questionId").value(s.kept().id()));
    }

    /** D-270: học viên đang mở bài vẫn gửi câu vừa bị bỏ, máy chủ bỏ qua và nhận các câu còn lại. */
    @Test
    void clientStillSendingDeletedQuestionCanSaveAndSubmit() throws Exception {
        var s = start();
        deleteByCms(s.removed().id());
        expectRemovedIgnored(s);
    }

    @Test
    void clientStillSendingArchivedQuestionCanSaveAndSubmit() throws Exception {
        var s = start();
        archive(s.removed().id());
        expectRemovedIgnored(s);
    }

    private void expectRemovedIgnored(Started s) throws Exception {
        Object gone = answer(s.removed().id(), s.removed().right());
        Object kept = answer(s.kept().id(), s.kept().right());
        draft(s, gone, kept).andExpect(status().isOk()).andExpect(jsonPath("$.answers.length()").value(1))
                .andExpect(jsonPath("$.answers[0].questionId").value(s.kept().id()));
        submit(s, gone, kept).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(1))
                .andExpect(jsonPath("$.maxScore").value(1));
    }

    /** Câu còn hoạt động của bộ khác vẫn 400, chỉ số theo danh sách client gửi (kể cả câu đã bỏ đứng trước). */
    @Test
    void foreignQuestionBesideRemovedOneIsStillRejectedAtItsClientIndex() throws Exception {
        var s = start();
        var other = start();
        deleteByCms(s.removed().id());
        Object gone = answer(s.removed().id(), s.removed().right());
        Object foreign = answer(other.kept().id(), other.kept().right());
        Object kept = answer(s.kept().id(), s.kept().right());
        for (var call : List.of(draft(s, gone, foreign), submit(s, gone, foreign))) {
            var body = call.andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertTrue(body.contains("answers[1].questionId"), body);
        }
        submit(s, gone, kept, kept).andExpect(status().isBadRequest()); // câu trùng vẫn lỗi
    }
}
