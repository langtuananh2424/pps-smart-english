package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.speaking.EngineModels.Analysis;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import com.pps.smartenglish.ai.speaking.SpeakingEngineException;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Tester #301 mục 3: no_signal và phản hồi hỏng ở lượt đã nộp và bài giao: không chấm 0 từ dữ liệu rỗng, hoàn lượt đúng một lần. */
class SpeakingNoSignalTesterTest extends AiTestSupport {

    private static final String CUE = "{\"part\":1,\"prompt\":\"Describe a trip.\"}";

    @Autowired FakeSpeakingEngineClient engine;
    @Autowired FakeStorage storage;

    @BeforeEach
    void resetEngine() {
        engine.reset();
    }

    private static byte[] wav(int seconds) {
        int data = seconds * 32000;
        return ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes())
                .put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2)
                .putShort((short) 16).put("data".getBytes()).putInt(data).array();
    }

    /** Nộp bản ghi trong lượt rồi nộp luôn cả lượt; trả mã bản ghi. */
    private long recordThenSubmitAttempt(Account u, long q, long attempt) throws Exception {
        guard.resetRateLimit(u.id());
        long id = idOf(postJson("/api/speaking/submissions", u, Map.of("questionId", q, "attemptId", attempt)).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(20));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of()).andExpect(status().isAccepted());
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of())).andExpect(status().isOk());
        return id;
    }

    private String subStatus(long id) {
        return jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, id);
    }

    private int refunds(Account u) {
        return count("select count(*) from ai_quota_ledger where user_id = ? and reason = 'REFUND'", u.id());
    }

    private record Self(Account u, long attempt, long submission) {}

    private Self self() throws Exception {
        var u = student(5);
        long bank = bank(true);
        long q = question(bank, "SPEAKING", 1, "Describe a trip.", CUE, "{}");
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        return new Self(u, attempt, recordThenSubmitAttempt(u, q, attempt));
    }

    @Test
    void noSignalAfterSubmitIsRetriedOnceThenUnclearWithOneRefund() throws Exception {
        var s = self();
        assertEquals(4, balance(s.u()));
        engine.setAnalysis(words -> new Analysis(List.of(), null));
        assertEquals(1, runner.runDueNow());
        assertEquals("GRADING", subStatus(s.submission()));
        assertEquals(4, balance(s.u()));
        assertEquals(1, runner.runDueNow());
        assertEquals("UNCLEAR", subStatus(s.submission()));
        assertEquals(0, runner.runDueNow());
        assertEquals(5, balance(s.u()));
        assertEquals(1, refunds(s.u()));
        assertEquals(0, fake.calls(), "không gọi AI chấm bản ghi không có tín hiệu");
        getJson("/api/attempts/" + s.attempt(), s.u()).andExpect(jsonPath("$.results[0].aiFailure").value("bản ghi âm không rõ"))
                .andExpect(jsonPath("$.pendingJobs.length()").value(0));
    }

    @Test
    void noSignalOnceThenAGoodRunIsGradedAndKeepsTheCharge() throws Exception {
        var s = self();
        engine.setAnalysis(words -> new Analysis(List.of(), null));
        assertEquals(1, runner.runDueNow());
        engine.setAnalysis(null);
        assertEquals(1, runner.runDueNow());
        assertEquals("GRADED", subStatus(s.submission()));
        assertEquals(4, balance(s.u()));
        assertEquals(0, refunds(s.u()));
    }

    @Test
    void brokenResponsesAfterSubmitFailWithOneRefundAndAReason() throws Exception {
        var s = self();
        engine.failNext(100, new SpeakingEngineException(true, "Engine response is missing required fields", null));
        int runs = 0;
        while (runner.runDueNow() > 0 && runs < 20) {
            runs++;
            jdbc.update("update ai_jobs set run_after = TIMESTAMP '2000-01-01 00:00:00' where attempt_id = ? and status = 'PENDING'", s.attempt());
        }
        assertEquals("FAILED", subStatus(s.submission()));
        assertEquals(5, balance(s.u()));
        assertEquals(1, refunds(s.u()));
        getJson("/api/attempts/" + s.attempt(), s.u()).andExpect(jsonPath("$.results[0].aiFailure").exists())
                .andExpect(jsonPath("$.pendingJobs.length()").value(0));
    }

    @Test
    void noSignalInAssignedAttemptRefundsNothing() throws Exception {
        long bank = bank(false);
        long q = question(bank, "SPEAKING", 1, "Describe a trip.", CUE, "{}");
        long course = jdbc.queryForObject("select l.course_id from question_banks b join topics t on t.id = b.topic_id join course_levels l on l.id = t.level_id where b.id = ?",
                Long.class, bank);
        jdbc.update("update courses set delivery_mode = 'CLASS_BASED' where id = ?", course);
        var today = LocalDate.now(ClassService.VN);
        long cls = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", today.minusDays(1), "ends_on", today.plusDays(60),
                "mode", "ONLINE", "capacity", 20));
        var teacher = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", teacher.id());
        teacher = login(teacher.email(), PASSWORD);
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(), today.minusDays(2));
        var u = student(3);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00')", u.id(), course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                cls, course, u.id(), course + ":" + u.id());
        String base = "/api/classes/" + cls + "/assignments";
        long asg = idOf(postJson(base, teacher, Map.of("bankId", bank, "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString()))
                .andExpect(status().isCreated()), "id");
        long attempt = idOf(postJson(base + "/" + asg + "/start", u, Map.of()).andExpect(status().isOk()), "id");
        long id = recordThenSubmitAttempt(u, q, attempt);
        assertEquals(3, balance(u), "bài giao không trừ lượt");
        engine.setAnalysis(words -> new Analysis(List.of(), null));
        assertEquals(1, runner.runDueNow());
        assertEquals(1, runner.runDueNow());
        assertEquals("UNCLEAR", subStatus(id));
        assertEquals(3, balance(u), "không trừ thì không hoàn");
        assertEquals(0, refunds(u));
        getJson("/api/attempts/" + attempt, u).andExpect(jsonPath("$.results[0].aiRefunded").value(false));
    }
}
