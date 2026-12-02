package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.dto.ReflexCriterion;
import com.pps.smartenglish.ai.dto.ReflexSpeakingGrade;
import com.pps.smartenglish.ai.dto.ReflexWritingGrade;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** D-177: GV, DM, P của Video phản xạ, Đạt/Chưa đạt từng câu, bản sửa ở lần Viết cuối và trừ lượt bước Viết. */
class VideoReflexGradingTest extends VideoReflexTestSupport {

    private static final String SHORT = "{\"at\":45,\"prompt\":\"What did you do after school?\"}";

    @Autowired FakeSpeakingEngineClient engine;

    private static ReflexSpeakingGrade speaking(double v) {
        var c = new ReflexCriterion(List.of(v, v, v, v, v), 100);
        return new ReflexSpeakingGrade(c, c, List.of(), 0, "Câu trả lời đúng ý.");
    }

    private long passWriting(Account u, long q, long attempt) throws Exception {
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        fake.override(ReflexWritingGrade.class, grade(100));
        assertEquals(1, runner.runDueNow());
        return q;
    }

    @Test
    void speakingStoresEachCriterionAndAnswerIsPassedAboveThreshold() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", "{\"at\":30,\"prompt\":\"Describe a place.\",\"cue\":\"Where is it?\"}");
        long attempt = startAttempt(u, bank);
        long sub = record(u, q, attempt);
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        assertEquals(1, runner.runDueNow());

        String result = jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, sub);
        var r = json.readTree(result);
        assertEquals(80, r.path("scorePercent").asInt());
        assertEquals("GV", r.path("criteria").get(0).path("code").asText());
        assertEquals(80, r.path("criteria").get(0).path("percent").asInt());
        assertEquals(80, r.path("criteria").get(1).path("percent").asInt()); // DM
        assertEquals(90, r.path("criteria").get(2).path("percent").asInt()); // P: engine 0,92 bị trần 90
        assertFalse(r.has("bands"));
        getJson("/api/attempts/" + attempt, u).andExpect(jsonPath("$.results[0].reflex.passed").value(true))
                .andExpect(jsonPath("$.results[0].reflex.exhausted").value(false)).andExpect(jsonPath("$.results[0].reflex.scorePercent").value(80))
                .andExpect(jsonPath("$.results[0].reflex.criteria[2].name").value("Phát âm"));
    }

    @Test
    void belowThresholdIsNotPassedAndExhaustedOnlyAfterLastRecording() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", "{\"at\":30,\"prompt\":\"Describe a place.\",\"cue\":\"Where is it?\"}");
        long q2 = reflexQuestion(bank, "VIDEO_DISCUSS", "{\"at\":60,\"prompt\":\"Talk about it.\",\"instruction\":\"Say more.\"}");
        long attempt = startAttempt(u, bank);
        fake.override(ReflexSpeakingGrade.class, speaking(0.5)); // GV 50, DM 50, P 90 -> 63 làm tròn xuống 60
        record(u, q, attempt);
        for (int i = 0; i < 3; i++) {
            record(u, q2, attempt);
        }
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        assertEquals(4, runner.runDueNow());
        var res = getJson("/api/attempts/" + attempt, u).andReturn().getResponse().getContentAsString();
        for (var item : json.readTree(res).path("results")) {
            var reflex = item.path("reflex");
            assertEquals(60, reflex.path("scorePercent").asInt());
            assertFalse(reflex.path("passed").asBoolean());
            assertEquals(item.path("questionId").asLong() == q2, reflex.path("exhausted").asBoolean()); // chỉ câu hết 3 lần ghi
        }
    }

    @Test
    void shortRecordingIsCappedByGate() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", "{\"at\":30,\"prompt\":\"Describe a place.\",\"cue\":\"Where is it?\"}");
        long attempt = startAttempt(u, bank);
        engine.setTranscript(FakeSpeakingEngineClient.spoken(5, 0.1, 0.9)); // 5 từ: cổng C3 trần DM và P ở 40%
        long sub = record(u, q, attempt, 10); // 10 giây: 5 từ vẫn đủ rõ (0,5 từ/giây)
        assertEquals(1, runner.runDueNow());
        var r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, sub));
        assertEquals(40, r.path("criteria").get(1).path("percent").asInt());
        assertEquals(40, r.path("criteria").get(2).path("percent").asInt());
    }

    @Test
    void correctionAppearsOnlyAfterTheLastFailedWrite() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        String view = "/api/attempts/" + attempt + "/video-reflex/" + q;
        fake.override(ReflexWritingGrade.class, grade(30));
        for (int i = 0; i < 2; i++) {
            writeOnce(u, q, attempt).andExpect(status().isAccepted());
            assertEquals(1, runner.runDueNow());
            getJson(view, u).andExpect(jsonPath("$.writeHint").doesNotExist()).andExpect(jsonPath("$.score").doesNotExist());
        }
        assertEquals(0, count("select count(*) from ai_jobs where kind = 'WRITING_GRADE' and output::text like '%correctedAnswer%'"
                + " and attempt_id = ?", attempt)); // hai lần đầu không sinh bản sửa

        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        assertEquals(1, runner.runDueNow());
        getJson(view, u).andExpect(jsonPath("$.writeHint.correctedAnswer").value("I went home after school and did my homework."))
                .andExpect(jsonPath("$.writeHint.practiceTip").exists()).andExpect(jsonPath("$.speakOpen").value(true))
                .andExpect(jsonPath("$.writePassed").value(false));
    }

    @Test
    void noCorrectionWhenLastWritePasses() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        fake.override(ReflexWritingGrade.class, grade(30));
        for (int i = 0; i < 2; i++) {
            writeOnce(u, q, attempt).andExpect(status().isAccepted());
            assertEquals(1, runner.runDueNow());
        }
        fake.override(ReflexWritingGrade.class, grade(90));
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        assertEquals(1, runner.runDueNow());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writePassed").value(true))
                .andExpect(jsonPath("$.writeHint").doesNotExist());
    }

    @Test
    void writingStepSpendsOneAiTurnEachSubmit() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        fake.override(ReflexWritingGrade.class, grade(30));
        writeOnce(u, q, attempt).andExpect(status().isAccepted()).andExpect(jsonPath("$.quotaRemaining").value(9));
        assertEquals(9, balance(u));
        assertEquals(1, count("select count(*) from ai_jobs where attempt_id = ? and kind = 'WRITING_GRADE' and charged = true", attempt));
        assertEquals(1, runner.runDueNow());
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        assertEquals(8, balance(u));
    }

    @Test
    void writingStepNeedsAnAiTurn() throws Exception {
        var u = student(0);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        guard.resetRateLimit(u.id());
        postJson("/api/writing/sessions", u, Map.of("questionId", q, "attemptId", attempt)).andExpect(status().isPaymentRequired());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writeUsed").value(0));
    }
}
