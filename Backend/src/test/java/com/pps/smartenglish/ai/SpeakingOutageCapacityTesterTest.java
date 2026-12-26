package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

/** Engine Nói ngừng: job Nói bị hoãn không được chiếm hết trần hàng đợi của bài Viết. */
@org.springframework.test.context.TestPropertySource(properties = "app.ai.max-pending=1")
class SpeakingOutageCapacityTesterTest extends AiTestSupport {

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
    void deferredSpeakingJobsDoNotBlockWriting() throws Exception {
        long a = jobOf(speakingSubmission(student(5)));
        long b = jobOf(speakingSubmission(student(5)));
        engine.failNext(2, SpeakingEngineException.deferred("Engine circuit is open", Duration.ofSeconds(30)));
        runner.runDueNow();
        assertEquals("PENDING", jobStatus(a));
        assertEquals("PENDING", jobStatus(b));
        var u = student(5);
        long session = newSession(u, writingQuestion(bank(true)));
        postJson("/api/writing/sessions/" + session + "/submit", u, Map.of("finalText", "I agree with online learning because it is flexible."),
                UUID.randomUUID().toString()).andExpect(status().isAccepted());
    }
}
