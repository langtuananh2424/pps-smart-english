package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.dto.ReflexWritingGrade;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** D-158, D-145: Video phản xạ chấm như Nói gắn lượt; VIDEO_SHORT có bước Viết mở bước Nói; tối đa 3 lần ghi mỗi câu. */
class VideoReflexFlowTest extends VideoReflexTestSupport {

    @Test
    void fourthRecordingIsRejected() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_CUE", "{\"at\":30,\"prompt\":\"Describe a place.\",\"cue\":\"Where is it?\"}");
        long attempt = startAttempt(u, bank);
        getJson("/api/speaking/questions/" + q + "?attemptId=" + attempt, u).andExpect(jsonPath("$.maxSeconds").value(60));
        for (int i = 0; i < 3; i++) {
            record(u, q, attempt);
        }
        permit(u, q, attempt).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("recording_limit_reached"));
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.recordUsed").value(3)).andExpect(jsonPath("$.recordMax").value(3))
                .andExpect(jsonPath("$.speakOpen").value(true));
    }

    @Test
    void shortSpeakingStepClosedUntilWritten() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", "{\"at\":45,\"prompt\":\"What did you do after school?\"}");
        long attempt = startAttempt(u, bank);
        getJson("/api/speaking/questions/" + q + "?attemptId=" + attempt, u).andExpect(jsonPath("$.maxSeconds").value(30));
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.speakOpen").value(false)).andExpect(jsonPath("$.writeUsed").value(0));
        permit(u, q, attempt).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("writing_step_required"));

        // viết chưa đạt ngưỡng 70%: vẫn đóng, còn lượt viết
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writePending").value(true)).andExpect(jsonPath("$.speakOpen").value(false));
        fake.override(ReflexWritingGrade.class, grade(40));
        assertEquals(1, runner.runDueNow());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writeUsed").value(1)).andExpect(jsonPath("$.writePassed").value(false))
                .andExpect(jsonPath("$.speakOpen").value(false)).andExpect(jsonPath("$.score").doesNotExist());
        permit(u, q, attempt).andExpect(status().isConflict());

        // lần viết thứ hai đạt: mở bước Nói
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        fake.override(ReflexWritingGrade.class, grade(90));
        assertEquals(1, runner.runDueNow());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writePassed").value(true)).andExpect(jsonPath("$.speakOpen").value(true));
        permit(u, q, attempt).andExpect(status().isCreated());
    }

    @Test
    void writeLimitOpensSpeakingAndBlocksFurtherSubmits() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", "{\"at\":45,\"prompt\":\"What did you do after school?\"}");
        long attempt = startAttempt(u, bank);
        fake.override(ReflexWritingGrade.class, grade(30));
        for (int i = 0; i < 3; i++) {
            writeOnce(u, q, attempt).andExpect(status().isAccepted());
            assertEquals(1, runner.runDueNow());
        }
        writeOnce(u, q, attempt).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("writing_limit_reached"));
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, u).andExpect(jsonPath("$.writeUsed").value(3)).andExpect(jsonPath("$.writePassed").value(false))
                .andExpect(jsonPath("$.speakOpen").value(true));
        permit(u, q, attempt).andExpect(status().isCreated());
    }

    @Test
    void attemptScoreComesFromSpeakingNotWriting() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", "{\"at\":45,\"prompt\":\"What did you do after school?\"}");
        long attempt = startAttempt(u, bank);
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        fake.override(ReflexWritingGrade.class, grade(100));
        assertEquals(1, runner.runDueNow());
        long sub = record(u, q, attempt);
        getJson("/api/attempts/" + attempt + "/ai-sessions", u).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].kind").value("SPEAKING"))
                .andExpect(jsonPath("$.data[0].id").value(sub));

        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.maxScore").value(1)).andExpect(jsonPath("$.score").doesNotExist());
        assertEquals(1, runner.runDueNow());
        // D-177: điểm câu = trung bình GV 80, DM 80, P 90 (92 bị trần 90) làm tròn xuống bội 5; overall quy từ % theo band tối đa
        getJson("/api/attempts/" + attempt, u).andExpect(jsonPath("$.score").value(0.8));
    }

    @Test
    void writtenButNeverSpokenScoresZero() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_SHORT", "{\"at\":45,\"prompt\":\"What did you do after school?\"}");
        long attempt = startAttempt(u, bank);
        writeOnce(u, q, attempt).andExpect(status().isAccepted());
        fake.override(ReflexWritingGrade.class, grade(100));
        assertEquals(1, runner.runDueNow());
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.maxScore").value(1)).andExpect(jsonPath("$.score").value(0));
    }

    @Test
    void anotherStudentCannotUseMyAttempt() throws Exception {
        var u = student(10);
        var other = student(10);
        long bank = bank(true);
        long q = reflexQuestion(bank, "VIDEO_PICTURE", "{\"at\":12,\"prompt\":\"Describe the picture.\"}");
        long attempt = startAttempt(u, bank);
        permit(other, q, attempt).andExpect(status().isNotFound());
        getJson("/api/attempts/" + attempt + "/video-reflex/" + q, other).andExpect(status().isNotFound());
        guard.resetRateLimit(other.id());
        postJson("/api/writing/sessions", other, Map.of("questionId", q, "attemptId", attempt)).andExpect(status().isNotFound());
    }
}
