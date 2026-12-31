package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * D-183, D-197, D-198 (#28): bộ luyện phản xạ nói. Từng câu chấm nền bằng engine không trừ lượt; nộp lượt có ít nhất một câu thì trừ
 * 1 lượt và job chấm bộ chờ job engine xong rồi mới gọi Cam một lần; job bộ lỗi thì hoàn lượt. (Cần Docker: Testcontainers.)
 */
class SpeakingReflexFlowTest extends VideoReflexTestSupport {

    private static final String PAYLOAD = "{\"prompt\":\"What is your name?\",\"maxSeconds\":20}";

    @Autowired FakeSpeakingEngineClient engine;

    private long reflexQuestion(long bank, int order) {
        return question(bank, "SPEAKING_REFLEX", order, "What is your name?", PAYLOAD, null);
    }

    /** Ghi và xác nhận kèm reflexMs. */
    private long recordWith(Account u, long q, long attempt, Object reflexMs) throws Exception {
        long id = idOf(permit(u, q, attempt).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(6));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of("reflexMs", reflexMs)).andExpect(status().isAccepted());
        return id;
    }

    private void submit(Account u, long attempt) throws Exception {
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
    }

    private JsonNode result(long submission) throws Exception {
        return json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, submission));
    }

    @Test
    void perQuestionJobsAreFreeAndSubmitChargesOnceThenSetJobGradesMeaning() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q1 = reflexQuestion(bank, 1);
        long q2 = reflexQuestion(bank, 2);
        long attempt = startAttempt(u, bank);
        long s1 = recordWith(u, q1, attempt, 1500);
        long s2 = recordWith(u, q2, attempt, 5000);
        assertEquals(10, balance(u)); // từng câu chấm nền không trừ lượt
        assertEquals(2, count("select count(*) from ai_jobs where attempt_id = ? and kind = 'SPEAKING_GRADE' and charged = false", attempt));
        assertEquals(1500, count("select reflex_ms from speaking_submissions where id = ?", s1));

        submit(u, attempt);
        assertEquals(9, balance(u)); // một lượt cho cả bộ
        assertEquals(1, count("select count(*) from ai_jobs where attempt_id = ? and kind = 'REFLEX_SET_GRADE' and charged = true", attempt));
        assertEquals(3, runner.runDueNow()); // hai job engine rồi job bộ trong cùng vòng

        var r1 = result(s1);
        assertEquals("FAST", r1.path("reflex").path("speed").asText());
        assertEquals("SLOW", result(s2).path("reflex").path("speed").asText());
        assertEquals(2000, r1.path("reflex").path("fastBelowMs").asInt());
        assertEquals("RIGHT", r1.path("reflex").path("meaning").asText());
        assertTrue(r1.path("overall").isNumber());
        assertEquals(0, count("select count(*) from student_answers where attempt_id = ? and credit is null", attempt));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ? and status <> 'DONE'", attempt));
    }

    @Test
    void reflexMsOutsideRangeIsStoredAsNull() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        long tooBig = recordWith(u, q, attempt, 20_001); // maxSeconds 20
        long negative = recordWith(u, q, attempt, -1);
        long edge = recordWith(u, q, attempt, 20_000);
        assertNull(jdbc.queryForObject("select reflex_ms from speaking_submissions where id = ?", Integer.class, tooBig));
        assertNull(jdbc.queryForObject("select reflex_ms from speaking_submissions where id = ?", Integer.class, negative));
        assertEquals(20_000, jdbc.queryForObject("select reflex_ms from speaking_submissions where id = ?", Integer.class, edge));
    }

    @Test
    void noAnswerMeansNoSetJobAndNoCharge() throws Exception {
        var u = student(10);
        long bank = bank(true);
        reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        submit(u, attempt);
        assertEquals(10, balance(u));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ?", attempt));
    }

    @Test
    void skippedQuestionsAreNotGradedButTheAnsweredOneIsChargedOnce() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q1 = reflexQuestion(bank, 1);
        reflexQuestion(bank, 2); // bỏ qua: không bản ghi
        long attempt = startAttempt(u, bank);
        recordWith(u, q1, attempt, 900);
        submit(u, attempt);
        assertEquals(9, balance(u));
        assertEquals(2, runner.runDueNow());
        assertEquals(0, count("select count(*) from student_answers where attempt_id = ? and credit is null", attempt));
    }

    /** D-48: engine không có tín hiệu (analysis rỗng) thì câu phản xạ cũng "không chấm", không tính điểm phát âm 0. */
    @Test
    void noSignalAnalysisIsNotGradedInReflexSet() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        engine.setAnalysis(words -> new com.pps.smartenglish.ai.speaking.EngineModels.Analysis(List.of(), null));
        long s = recordWith(u, q, attempt, 800);
        submit(u, attempt);
        runner.runDueNow();
        runner.runDueNow();
        assertEquals("UNCLEAR", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, s));
        assertEquals("low_confidence", result(s).path("reason").asText());
    }

    @Test
    void silentRecordingIsNotGradedAndStillCountsAsAnAnswer() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        engine.setTranscript(new Transcript("", List.of())); // transcript rỗng
        long s = recordWith(u, q, attempt, 800);
        submit(u, attempt);
        runner.runDueNow();
        runner.runDueNow();
        assertEquals("UNCLEAR", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, s));
        assertEquals(0, jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", Integer.class, attempt, q));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ? and kind = 'SPEAKING_GRADE' and charged = true", attempt));
    }

    @Test
    void shortAnswerIsStillGradedBelowTheNormalSpeakingThreshold() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        engine.setTranscript(FakeSpeakingEngineClient.spoken(2, 0.1, 0.9)); // 2 từ: Nói thường sẽ UNCLEAR (dưới 5 từ)
        long s = recordWith(u, q, attempt, 800);
        assertEquals(1, runner.runDueNow());
        assertEquals("GRADED", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, s));
    }

    @Test
    void setJobWaitsForEngineJobsWithoutSpendingAnAttempt() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = recordWith(u, q, attempt, 900);
        submit(u, attempt);
        jdbc.update("update ai_jobs set run_after = now() + interval '1 hour' where kind = 'SPEAKING_GRADE'"); // engine chưa xong
        assertEquals(1, runner.runDueNow()); // job bộ bị hoãn
        assertEquals("PENDING", jdbc.queryForObject("select status from ai_jobs where kind = 'REFLEX_SET_GRADE' and attempt_id = ?", String.class, attempt));
        assertEquals(0, count("select attempts from ai_jobs where kind = 'REFLEX_SET_GRADE' and attempt_id = ?", attempt));
        assertEquals(0, fake.calls()); // chưa gọi Cam

        jdbc.update("update ai_jobs set run_after = now() where kind = 'SPEAKING_GRADE'");
        assertEquals(1, runner.runDueNow()); // chỉ engine chạy, job bộ còn chờ run_after
        jdbc.update("update ai_jobs set run_after = now() where kind = 'REFLEX_SET_GRADE'");
        assertEquals(1, runner.runDueNow());
        assertEquals(1, fake.calls()); // Cam đúng một lần
        assertEquals("RIGHT", result(s).path("reflex").path("meaning").asText());
    }

    @Test
    void failedSetJobRefundsTheTurnAndStillScoresFromEngine() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = recordWith(u, q, attempt, 900);
        submit(u, attempt);
        assertEquals(9, balance(u));
        fake.failNext(1, new AiCallException(false, "refused", null, null));
        runner.runDueNow();
        assertEquals("FAILED", jdbc.queryForObject("select status from ai_jobs where kind = 'REFLEX_SET_GRADE' and attempt_id = ?", String.class, attempt));
        assertEquals(10, balance(u)); // hoàn lượt
        var r = result(s);
        assertNull(r.path("reflex").get("meaning")); // không có "đúng ý"
        assertTrue(r.path("overall").isNumber());
        assertNotNull(jdbc.queryForObject("select credit from student_answers where attempt_id = ?", java.math.BigDecimal.class, attempt));
    }

    @Test
    void outOfQuotaAtSubmitStillSubmitsWithoutMeaning() throws Exception {
        var u = student(1);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = recordWith(u, q, attempt, 900);
        jdbc.update("update user_ai_quota set balance = 0 where user_id = ?", u.id()); // tiêu ở nơi khác giữa chừng
        submit(u, attempt);
        assertEquals(1, count("select count(*) from ai_jobs where attempt_id = ? and kind = 'REFLEX_SET_GRADE' and charged = false", attempt));
        runner.runDueNow();
        runner.runDueNow();
        assertEquals(0, fake.calls()); // không gọi Cam
        assertEquals("Chưa chấm vì hết lượt", result(s).path("reflex").path("meaningNote").asText());
        assertEquals(0, balance(u));
    }

    @Test
    void startingWithoutAnyTurnIsRejected() throws Exception {
        var u = student(0);
        long bank = bank(true);
        reflexQuestion(bank, 1);
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isPaymentRequired());
    }

    @Test
    void otherLearnersAttemptAndSubmissionAre404() throws Exception {
        var owner = student(10);
        var other = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(owner, bank);
        permit(other, q, attempt).andExpect(status().isNotFound());
        long s = recordWith(owner, q, attempt, 900);
        postJson("/api/speaking/submissions/" + s + "/complete", other, Map.of()).andExpect(status().isNotFound());
        getJson("/api/speaking/submissions/" + s, other).andExpect(status().isNotFound());
        getJson("/api/speaking/submissions/" + s, owner).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(s));
    }

    @Test
    void recordingCountPerQuestionIsCapped() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        long attempt = startAttempt(u, bank);
        for (int i = 0; i < 3; i++) {
            recordWith(u, q, attempt, 900);
        }
        permit(u, q, attempt).andExpect(status().isConflict()); // recording_limit_reached
    }

    @Test
    void questionOutsideAnAttemptIsRejected() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, 1);
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions", u, Map.of("questionId", q)).andExpect(status().isBadRequest());
    }
}
