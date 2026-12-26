package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.provider.AiJobDeferred;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Hoãn job: không trừ hai lần, không chấm hai lần. */
class AiDeferTesterTest extends AiTestSupport {

    private static final OffsetDateTime PAST = OffsetDateTime.parse("2000-01-01T00:00:00Z");

    @Autowired FakeStorage storage;
    @Autowired FakeSpeakingEngineClient engine;
    @Autowired com.pps.smartenglish.ai.worker.AiJobClaimer claimer;

    private long speakingSubmission(Account u) throws Exception {
        long q = question(bank(true), "SPEAKING", 1, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}");
        guard.resetRateLimit(u.id());
        long id = idOf(postJson("/api/speaking/submissions", u, Map.of("questionId", q)).andExpect(status().isCreated()), "submissionId");
        int data = 20 * 32000; // WAV mono 16 kHz 16-bit, 20 giây
        var wav = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(data);
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav.array());
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of()).andExpect(status().isAccepted());
        return id;
    }

    private long jobOf(long submissionId) {
        return jdbc.queryForObject("select job_id from speaking_submissions where id = ?", Long.class, submissionId);
    }

    private long writingJob(Account u) throws Exception {
        long session = newSession(u, writingQuestion(bank(true)));
        return idOf(postJson("/api/writing/sessions/" + session + "/submit", u,
                Map.of("finalText", "I agree with online learning because it is flexible."), UUID.randomUUID().toString()), "jobId");
    }

    private String jobStatus(long jobId) {
        return jdbc.queryForObject("select status from ai_jobs where id = ?", String.class, jobId);
    }

    @Autowired com.pps.smartenglish.ai.worker.AiJobFinisher finisher;

    private void dueNow(long jobId) {
        jdbc.update("update ai_jobs set run_after = ? where id = ?", PAST, jobId);
    }

    private int ledger(long jobId, String reason) {
        return count("select count(*) from ai_quota_ledger where ref_id = ? and reason = ?", jobId, reason);
    }

    @Test
    void deferredThenGradedJobIsChargedOnceAndNeverRefunded() throws Exception {
        var u = student(5);
        long jobId = writingJob(u);
        fake.failNext(3, new AiJobDeferred("circuit open", Duration.ofSeconds(30)));
        for (int i = 0; i < 4; i++) {
            dueNow(jobId);
            runner.runDueNow();
        }
        assertEquals("DONE", jobStatus(jobId));
        assertEquals(4, balance(u));
        assertEquals(1, ledger(jobId, "GRADING"));
        assertEquals(0, ledger(jobId, "REFUND"));
    }

    /** Worker cũ mất lease: mọi kết quả muộn (xong, lỗi, hoãn) bị bỏ qua, không hoàn lượt, không ghi đè. */
    @Test
    void lateWorkerCannotFinishFailOrDeferAJobTakenByAnother() throws Exception {
        var u = student(5);
        long jobId = writingJob(u);
        var first = claimer.claim(10).stream().filter(j -> j.getId() == jobId).findFirst().orElseThrow();
        jdbc.update("update ai_jobs set locked_until = ? where id = ?", PAST, jobId);
        var second = claimer.claim(10).stream().filter(j -> j.getId() == jobId).findFirst().orElseThrow();

        assertFalse(finisher.complete(first, json.createObjectNode(), j -> { throw new AssertionError("ghi kết quả muộn"); }));
        assertNull(finisher.fail(first, false, "late"));
        finisher.defer(first, Duration.ofSeconds(1));
        assertEquals("RUNNING", jobStatus(jobId));
        assertEquals(4, balance(u));
        assertTrue(finisher.complete(second, json.createObjectNode(), j -> { }));
        assertEquals(0, ledger(jobId, "REFUND"));
    }
}
