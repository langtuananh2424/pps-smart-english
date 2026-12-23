package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.provider.AiCallException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * D-248 (docs/ba/reflex-clip-spec.md): Clip phản xạ ba bước. Bước viết chấm cả vòng một lần và trừ 1 lượt mỗi vòng, hỏi lại câu chưa đạt,
 * vòng cuối có bản sửa; bước tập nói chỉ đánh dấu; bước nói chỉ mở sau hai bước trước, chấm engine từng câu và Cam cả clip một lần khi nộp.
 * (Cần Docker: Testcontainers.)
 */
class ReflexClipFlowTest extends VideoReflexTestSupport {

    private record Clip(long bank, long q1, long q2) {}

    private Clip clip() {
        long bank = bank(true);
        long group = insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 300));
        long q2 = question(bank, "REFLEX_CLIP", 1, "Clip", "{\"prompt\":\"Why do you like it?\",\"at\":40.5,\"sampleAnswer\":\"Because it is fun.\"}", null);
        long q1 = question(bank, "REFLEX_CLIP", 2, "Clip", "{\"prompt\":\"What is your favourite sport?\",\"at\":12.3}", null);
        jdbc.update("update questions set group_id = ? where bank_id = ?", group, bank);
        return new Clip(bank, q1, q2);
    }

    private JsonNode view(Account u, long attempt) throws Exception {
        return json.readTree(getJson("/api/attempts/" + attempt + "/reflex-clip", u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private org.springframework.test.web.servlet.ResultActions round(Account u, long attempt, Map<Long, String> answers) throws Exception {
        guard.resetRateLimit(u.id());
        var items = answers.entrySet().stream().map(e -> Map.of("questionId", e.getKey(), "text", e.getValue())).toList();
        return postJson("/api/attempts/" + attempt + "/reflex-clip/rounds", u, Map.of("answers", items));
    }

    private void rehearse(Account u, long attempt, long q) throws Exception {
        postJson("/api/attempts/" + attempt + "/reflex-clip/rehearsals/" + q, u, Map.of()).andExpect(status().isOk());
    }

    private long speak(Account u, long q, long attempt) throws Exception {
        long id = idOf(permit(u, q, attempt).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(6));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of("reflexMs", 1200)).andExpect(status().isAccepted());
        return id;
    }

    private JsonNode question(JsonNode view, long id) {
        for (JsonNode q : view.path("questions")) {
            if (q.path("questionId").asLong() == id) {
                return q;
            }
        }
        throw new AssertionError("Không có câu " + id);
    }

    @Test
    void threeStagesInOrderWithRoundsRehearsalAndOneClipGrade() throws Exception {
        var u = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());

        JsonNode v = view(u, attempt);
        assertEquals("WRITE", v.path("stage").asText());
        assertEquals(1, v.path("round").asInt());
        assertEquals(c.q1(), v.path("questions").get(0).path("questionId").asLong()); // theo mốc tăng dần
        assertEquals(2, v.path("openQuestionIds").size());
        permit(u, c.q1(), attempt).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("clip_stage_locked"));

        round(u, attempt, Map.of(c.q1(), "I like football.", c.q2(), "wrong answer")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(true));
        assertEquals(9, balance(u)); // một lượt cho cả vòng
        round(u, attempt, Map.of(c.q2(), "again")).andExpect(status().isConflict()); // vòng trước còn đang chấm
        assertEquals(1, runner.runDueNow());
        assertEquals(1, fake.calls()); // một lần Cam cho cả vòng
        v = view(u, attempt);
        assertEquals(2, v.path("round").asInt());
        assertTrue(question(v, c.q1()).path("passed").asBoolean());
        assertFalse(question(v, c.q2()).path("passed").asBoolean());
        assertTrue(question(v, c.q2()).path("correction").isMissingNode()); // chưa phải vòng cuối: không có bản sửa
        assertEquals(List.of(c.q2()), List.of(v.path("openQuestionIds").get(0).asLong()));

        round(u, attempt, Map.of(c.q1(), "again", c.q2(), "wrong again")).andExpect(status().isBadRequest()); // câu đã đạt không viết lại
        round(u, attempt, Map.of(c.q2(), "still wrong")).andExpect(status().isOk());
        runner.runDueNow();
        round(u, attempt, Map.of(c.q2(), "wrong for the last time")).andExpect(status().isOk());
        runner.runDueNow();
        assertEquals(7, balance(u));
        v = view(u, attempt);
        assertEquals("REHEARSE", v.path("stage").asText()); // hết 3 vòng thì sang bước tập nói dù còn câu chưa đạt
        assertEquals("Fixed: wrong for the last time", question(v, c.q2()).path("correction").asText());

        rehearse(u, attempt, c.q1());
        permit(u, c.q1(), attempt).andExpect(status().isConflict()); // còn câu chưa tập
        rehearse(u, attempt, c.q2());
        rehearse(u, attempt, c.q2()); // gọi lại không lỗi
        assertEquals("PERFORM", view(u, attempt).path("stage").asText());

        long s1 = speak(u, c.q1(), attempt);
        speak(u, c.q2(), attempt);
        assertEquals(7, balance(u)); // từng câu nói chấm nền không trừ lượt
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        assertEquals(6, balance(u)); // một lượt cho cả clip
        assertEquals(3, runner.runDueNow()); // hai job engine rồi job chấm clip
        JsonNode r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, s1));
        assertEquals(80, r.path("reflex").path("gv").asInt());
        assertEquals(70, r.path("reflex").path("dm").asInt());
        assertTrue(r.path("overall").isNumber());
        assertTrue(fake.lastUserPrompt().contains("I like football.")); // câu đã viết đi kèm khi chấm clip
        assertEquals(0, count("select count(*) from student_answers where attempt_id = ? and credit is null", attempt));
    }

    @Test
    void roundMustAnswerExactlyTheOpenQuestions() throws Exception {
        var u = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        round(u, attempt, Map.of(c.q1(), "only one")).andExpect(status().isBadRequest());
        round(u, attempt, Map.of(c.q1(), "  ", c.q2(), "ok")).andExpect(status().isBadRequest());
        round(u, attempt, Map.of(c.q1(), "x".repeat(501), c.q2(), "ok")).andExpect(status().isBadRequest());
        assertEquals(10, balance(u));
        assertEquals(0, count("select count(*) from reflex_clip_answers where attempt_id = ?", attempt));
    }

    @Test
    void rehearsalOpensOnlyAfterWriting() throws Exception {
        var u = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        postJson("/api/attempts/" + attempt + "/reflex-clip/rehearsals/" + c.q1(), u, Map.of()).andExpect(status().isConflict());
    }

    @Test
    void failedRoundIsRefundedAndCanBeSentAgain() throws Exception {
        var u = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        round(u, attempt, Map.of(c.q1(), "a", c.q2(), "b")).andExpect(status().isOk());
        fake.failNext(1, new AiCallException(false, "refused", null, null));
        runner.runDueNow();
        assertEquals(10, balance(u)); // hoàn lượt
        JsonNode v = view(u, attempt);
        assertEquals(1, v.path("round").asInt());
        assertFalse(v.path("pending").asBoolean());
        assertEquals(2, v.path("openQuestionIds").size());
        round(u, attempt, Map.of(c.q1(), "a", c.q2(), "b")).andExpect(status().isOk());
    }

    @Test
    void outOfQuotaRejectsTheRoundWithoutSavingIt() throws Exception {
        var u = student(0);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        round(u, attempt, Map.of(c.q1(), "a", c.q2(), "b")).andExpect(status().isPaymentRequired());
        assertEquals(0, count("select count(*) from reflex_clip_answers where attempt_id = ?", attempt));
    }

    @Test
    void learnerDoesNotSeeTheSampleAnswer() throws Exception {
        var u = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        String bank = getJson("/api/banks/" + c.bank() + "?attemptId=" + attempt, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(bank.contains("Why do you like it?"));
        assertFalse(bank.contains("Because it is fun."));
        assertFalse(bank.contains("sampleAnswer"));
    }

    @Test
    void otherLearnerCannotReadTheProgress() throws Exception {
        var u = student(10);
        var other = student(10);
        var c = clip();
        long attempt = startAttempt(u, c.bank());
        getJson("/api/attempts/" + attempt + "/reflex-clip", other).andExpect(status().isNotFound());
        round(other, attempt, Map.of(c.q1(), "a", c.q2(), "b")).andExpect(status().isNotFound());
    }
}
