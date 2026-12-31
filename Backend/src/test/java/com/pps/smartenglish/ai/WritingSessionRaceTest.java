package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.repository.WritingSessionRepository;
import com.pps.smartenglish.ai.service.AiJobService;
import com.pps.smartenglish.ai.service.WritingSessionUpdater;
import com.pps.smartenglish.support.LockRace;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-AI-01, FR-AI-02: kết quả gợi ý và bước trả lời song song không được ghi đè phiên bằng bản đọc cũ. */
class WritingSessionRaceTest extends AiTestSupport {

    @Autowired WritingSessionRepository sessions;
    @Autowired WritingSessionUpdater updater;
    @Autowired AiJobService aiJobs;
    @Autowired TransactionTemplate tx;

    private long session;
    private Account user;

    private void setUp() throws Exception {
        user = student(5);
        session = newSession(user, writingQuestion(bank(true)));
    }

    private int submit() throws Exception {
        guard.resetRateLimit(user.id());
        return postJson("/api/writing/sessions/" + session + "/submit", user, Map.of("finalText", "I agree with online learning."),
                UUID.randomUUID().toString()).andReturn().getResponse().getStatus();
    }

    private void assertStillSubmitted() {
        var row = jdbc.queryForMap("select status, grade_job_id, submitted_at from writing_sessions where id = ?", session);
        assertEquals("SUBMITTED", row.get("status"));
        assertNotNull(row.get("grade_job_id"));
        assertNotNull(row.get("submitted_at"));
    }

    /** Nộp chấm xen vào giữa lúc transaction hoàn tất job đã ghi phiên nhưng chưa commit. */
    private void submitWhileApplying(Consumer<WritingSessionUpdater> apply) throws Exception {
        setUp();
        assertEquals(202, LockRace.run(tx, jdbc, () -> {
            apply.accept(updater);
            return null;
        }, this::submit));
        assertStillSubmitted();
    }

    /** Ngược lại: nộp chấm chưa commit (như doSubmit: tạo job rồi claimSubmit) thì job gợi ý về. */
    private void applyWhileSubmitting(Consumer<WritingSessionUpdater> apply) throws Exception {
        setUp();
        LockRace.run(tx, jdbc, () -> {
            long job = aiJobs.enqueue(user.id(), AiJobKind.WRITING_GRADE, json.createObjectNode(), session).getId();
            return sessions.claimSubmit(session, job, Instant.now());
        }, () -> {
            tx.executeWithoutResult(t -> apply.accept(updater));
            return null;
        });
        assertStillSubmitted();
    }

    @Test
    void followupResultKeepsConcurrentSubmit() throws Exception {
        submitWhileApplying(u -> u.applyFollowup(session, true, null));
        applyWhileSubmitting(u -> u.applyFollowup(session, true, null));
    }

    @Test
    void draftResultKeepsConcurrentSubmit() throws Exception {
        submitWhileApplying(u -> u.applyDraft(session, "bản nháp"));
        applyWhileSubmitting(u -> u.applyDraft(session, "bản nháp"));
        assertEquals("bản nháp", jdbc.queryForObject("select draft from writing_sessions where id = ?", String.class, session));
    }

    @Test
    void twoParallelAnswersAcceptExactlyOne() throws Exception {
        setUp();
        guard.resetRateLimit(user.id());
        String url = "/api/writing/sessions/" + session + "/answer";
        int second = LockRace.run(tx, jdbc,
                () -> {
                    var res = postJson(url, user, Map.of("text", "first answer")).andReturn().getResponse();
                    assertEquals(true, res.getStatus() < 300, res.getContentAsString());
                    return null;
                },
                () -> postJson(url, user, Map.of("text", "second answer")).andReturn().getResponse().getStatus());
        assertEquals(409, second);
        assertEquals(1, count("select count(*) from ai_jobs where session_id = ?", session));
        assertEquals(1, count("select count(*) from writing_sessions where id = ? and turns::text like '%first answer%'", session));
    }
}
