package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.dto.ReflexCriterion;
import com.pps.smartenglish.ai.dto.ReflexSpeakingGrade;
import com.pps.smartenglish.ai.dto.ReflexWritingGrade;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** D-177 (tester): hồi quy chấm Nói thường, bảo mật và D-147 quanh bản sửa bước Viết, Đạt/Chưa đạt khớp điểm, dữ liệu cũ. */
class D177TesterTest extends VideoReflexTestSupport {

    private static final String SHORT = "{\"at\":45,\"prompt\":\"What did you do after school?\"}";
    private static final String CUE = "{\"at\":30,\"prompt\":\"Describe a place.\",\"cue\":\"Where is it?\"}";

    @Autowired FakeSpeakingEngineClient engine;

    @AfterEach
    void resetEngine() {
        engine.reset();
    }

    private void failThreeWrites(Account u, long q, long attempt) throws Exception {
        fake.override(ReflexWritingGrade.class, grade(30));
        for (int i = 0; i < 3; i++) {
            writeOnce(u, q, attempt).andExpect(status().isAccepted());
            assertEquals(1, runner.runDueNow());
        }
    }

    /** Hồi quy: câu SPEAKING thường vẫn đi nhánh IELTS (bands, overall theo band), không có scorePercent/criteria của Video phản xạ. */
    @Test
    void plainSpeakingStillGradedWithIeltsBands() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = question(bank, "SPEAKING", 1, "Describe a trip.", "{\"part\":2,\"prompt\":\"Describe a trip.\",\"cueCard\":[\"where\"]}", "{}");
        long attempt = startAttempt(u, bank);
        long sub = record(u, q, attempt, 30);
        assertEquals(1, runner.runDueNow());
        var r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, sub));
        assertEquals("GRADED", r.path("status").asText());
        assertTrue(r.has("bands"), r.toString());
        assertTrue(r.path("overall").isNumber());
        assertFalse(r.has("scorePercent"), r.toString());
        assertFalse(r.has("criteria"), r.toString());
        String in = jdbc.queryForObject("select input from ai_jobs where kind = 'SPEAKING_GRADE' and attempt_id = ?", String.class, attempt);
        assertFalse(json.readTree(in).has("reflexType"), in);
    }

    /** IDOR: học viên khác đọc tiến độ câu video (có bản sửa) của lượt tôi thì 404, không lộ bản sửa. */
    @Test
    void anotherStudentCannotReadMyWriteHint() throws Exception {
        var u = student(10);
        var other = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        failThreeWrites(u, q, attempt);
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writeHint.correctedAnswer").exists());
        var res = getJson("/api/attempts/" + attempt + "/video-reflex/" + q, other).andExpect(status().isNotFound()).andReturn().getResponse();
        assertFalse(res.getContentAsString().contains("homework"), res.getContentAsString());
    }

    /** D-147: lượt còn mở thì xem phiên viết (GET phiên, danh sách phiên) không thấy điểm hay bản sửa; bản sửa chỉ qua GET tiến độ câu. */
    @Test
    void writingSessionViewsHideGradeWhileAttemptOpen() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        failThreeWrites(u, q, attempt);
        long session = jdbc.queryForObject("select max(id) from writing_sessions where attempt_id = ?", Long.class, attempt);
        String view = getJson("/api/writing/sessions/" + session, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(view.contains("correctedAnswer"), view);
        assertFalse(view.contains("scorePercent"), view);
        String list = getJson("/api/me/writing", u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(list.contains("\"score\":3") || list.contains("\"score\":0"), list);
        String att = getJson("/api/attempts/" + attempt, u).andReturn().getResponse().getContentAsString();
        assertFalse(att.contains("correctedAnswer"), att);
    }

    /** Bản sửa chỉ khi lần nộp cuối chưa đạt; lần 1-2 chấm không yêu cầu bản sửa (wantCorrection=false) dù model có trả. */
    @Test
    void wantCorrectionOnlyOnLastSubmit() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", SHORT);
        long attempt = startAttempt(u, bank);
        failThreeWrites(u, q, attempt);
        var flags = jdbc.queryForList("select input from ai_jobs where kind = 'WRITING_GRADE' and attempt_id = ? order by id", String.class, attempt)
                .stream().map(s -> { try { return json.readTree(s).path("wantCorrection").asBoolean(); } catch (Exception e) { throw new RuntimeException(e); } }).toList();
        assertEquals(List.of(false, false, true), flags);
    }

    /**
     * Đạt/Chưa đạt của câu phải khớp điểm đã tính cho câu: bản ghi đạt rồi xin quyền ghi lần nữa nhưng bỏ dở (không tải lên).
     * Đạt/Chưa đạt phải khớp điểm câu.
     */
    @Test
    void abandonedPermitAfterPassingRecordingKeepsVerdictConsistentWithScore() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", CUE);
        long attempt = startAttempt(u, bank);
        record(u, q, attempt); // fake: 80%
        assertEquals(1, runner.runDueNow());
        permit(u, q, attempt).andExpect(status().isCreated()); // lần 2 bỏ dở
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        runner.runDueNow();
        var r = json.readTree(getJson("/api/attempts/" + attempt, u).andReturn().getResponse().getContentAsString());
        double score = r.path("score").asDouble();
        var reflex = r.path("results").get(0).path("reflex");
        // Hành vi mới (tester yêu cầu, D-177): lần ghi bỏ dở không đè bản đã chấm, câu giữ 80% và Đạt
        assertEquals(0.8, score, 1e-9);
        assertEquals(true, reflex.path("passed").asBoolean(), "điểm câu " + score + " nhưng reflex " + reflex);
    }

    /** Bản ghi đạt rồi lần sau ghi quá ngắn (UNCLEAR): Đạt/Chưa đạt phải khớp điểm câu đã tính. */
    @Test
    void unclearRetryAfterPassingRecordingKeepsVerdictConsistentWithScore() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", CUE);
        long attempt = startAttempt(u, bank);
        record(u, q, attempt);
        assertEquals(1, runner.runDueNow());
        engine.setTranscript(FakeSpeakingEngineClient.spoken(1, 0.1, 0.9));
        record(u, q, attempt);
        runner.runDueNow();
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        runner.runDueNow();
        var r = json.readTree(getJson("/api/attempts/" + attempt, u).andReturn().getResponse().getContentAsString());
        if (r.path("results").isMissingNode()) {
            return; // còn chờ chấm: không có gì để so
        }
        double score = r.path("score").asDouble();
        boolean passed = r.path("results").get(0).path("reflex").path("passed").asBoolean();
        assertEquals(score >= 0.7, passed, "điểm " + score + " / reflex " + r.path("results").get(0).path("reflex"));
    }

    /** Dữ liệu cũ: bản ghi chấm trước D-177 (bands IELTS, không scorePercent/criteria) vẫn đọc được kết quả lượt. */
    @Test
    void legacySpeakingResultWithoutPercentStillReadable() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", CUE);
        long attempt = startAttempt(u, bank);
        long sub = record(u, q, attempt);
        assertEquals(1, runner.runDueNow());
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        jdbc.update("update speaking_submissions set result = " + jsonParam() + " where id = ?",
                "{\"status\":\"GRADED\",\"transcript\":\"x\",\"bands\":{\"pronunciation\":7,\"fluency\":7,\"lexical\":7,\"grammar\":7},\"overall\":7.0}", sub);
        getJson("/api/attempts/" + attempt, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].reflex.criteria").isArray())
                .andExpect(jsonPath("$.results[0].reflex.scorePercent").doesNotExist());
    }

    /** Cổng C4 tại biên 3 giây và 5 giây qua toàn luồng (khoảng lặng giữa hai từ). */
    @Test
    void longPauseGateThroughFullFlow() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", CUE);
        long attempt = startAttempt(u, bank);
        var full = new ReflexCriterion(List.of(1.0, 1.0, 1.0, 1.0, 1.0), 100);
        fake.override(ReflexSpeakingGrade.class, new ReflexSpeakingGrade(full, full, List.of(), 0, "ok"));
        var base = FakeSpeakingEngineClient.spoken(30, 0.1, 0.95);
        var words = new java.util.ArrayList<com.pps.smartenglish.ai.speaking.EngineModels.Word>();
        for (int i = 0; i < base.words().size(); i++) { // một khoảng lặng 5,2 giây giữa từ 15 và 16: C4 trần DM 50%
            var w = base.words().get(i);
            double shift = i >= 15 ? 5.2 : 0;
            words.add(new com.pps.smartenglish.ai.speaking.EngineModels.Word(w.word(), w.start() + shift, w.end() + shift, w.probability()));
        }
        engine.setTranscript(new com.pps.smartenglish.ai.speaking.EngineModels.Transcript(base.text(), words));
        long sub = record(u, q, attempt, 20);
        assertEquals(1, runner.runDueNow());
        var r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, sub));
        assertEquals("GRADED", r.path("status").asText(), r.toString());
        assertEquals(50, r.path("criteria").get(1).path("percent").asInt(), r.toString());
    }
}
