package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.provider.AiJobDeferred;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import com.pps.smartenglish.ai.speaking.SpeakingEngineException;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Sự cố hàng đợi AI (FR-AI-03, FR-AI-05): lease, job treo, hoãn quá tuổi, header SSE. */
class AiResilienceTest extends AiTestSupport {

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

    @Test
    void speakingLeaseOutlivesTwoEngineCallsAndOneModelCall() throws Exception {
        long jobId = jobOf(speakingSubmission(student(5)));
        claimer.claim(10);
        var lease = Duration.between(
                jdbc.queryForObject("select updated_at from ai_jobs where id = ?", OffsetDateTime.class, jobId),
                jdbc.queryForObject("select locked_until from ai_jobs where id = ?", OffsetDateTime.class, jobId));
        assertTrue(lease.compareTo(Duration.ofSeconds(2 * 185 + 60)) > 0, "lease " + lease);
    }

    @Test
    void expiredLeaseWithNoAttemptsLeftAlsoFailsTheSubmission() throws Exception {
        var u = student(5);
        long submission = speakingSubmission(u);
        jdbc.update("update ai_jobs set status = 'RUNNING', attempts = 3, locked_until = ? where id = ?", PAST, jobOf(submission));
        runner.runDueNow();
        assertEquals("FAILED", jobStatus(jobOf(submission)));
        assertEquals("FAILED", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, submission));
        assertEquals(5, balance(u));
    }

    @Test
    void deferredJobOlderThanTheCapFailsAndRefunds() throws Exception {
        var u = student(5);
        long jobId = writingJob(u);
        jdbc.update("update ai_jobs set created_at = ? where id = ?", OffsetDateTime.now().minusHours(3), jobId);
        fake.failNext(1, new AiJobDeferred("circuit open", Duration.ofSeconds(30)));
        runner.runDueNow();
        assertEquals("FAILED", jobStatus(jobId));
        assertEquals(5, balance(u));
    }

    @Test
    void youngDeferredJobStaysPendingWithoutSpendingAnAttempt() throws Exception {
        var u = student(5);
        long jobId = writingJob(u);
        fake.failNext(1, new AiJobDeferred("circuit open", Duration.ofSeconds(30)));
        runner.runDueNow();
        assertEquals("PENDING", jobStatus(jobId));
        assertEquals(0, count("select attempts from ai_jobs where id = ?", jobId));
    }

    @Test
    void busyEngineDefersTheJobWithoutSpendingAnAttempt() throws Exception {
        var u = student(5);
        long submission = speakingSubmission(u);
        engine.failNext(1, SpeakingEngineException.deferred("Engine is busy", Duration.ofSeconds(5)));
        runner.runDueNow();
        assertEquals("PENDING", jobStatus(jobOf(submission)));
        assertEquals(0, count("select attempts from ai_jobs where id = ?", jobOf(submission)));
        assertEquals("GRADING", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, submission));
    }

    @Test
    void streamDisablesProxyBuffering() throws Exception {
        var u = student(5);
        long jobId = writingJob(u);
        runner.runDueNow();
        getJson("/api/ai/jobs/" + jobId + "/stream", u).andExpect(header().string("X-Accel-Buffering", "no"));
    }
}
