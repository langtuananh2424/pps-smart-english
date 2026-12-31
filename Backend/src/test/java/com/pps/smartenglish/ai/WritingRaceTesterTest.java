package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.service.WritingSessionUpdater;
import com.pps.smartenglish.support.LockRace;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester #301 mục 4: mọi bước ghi phiên Viết chạy cùng lúc (kể cả nộp lượt) không deadlock, không trừ lượt hai lần. */
class WritingRaceTesterTest extends AiTestSupport {

    private static final int ROUNDS = 15;
    private static final int QUOTA = 20;

    @Autowired WritingSessionUpdater updater;
    @Autowired TransactionTemplate tx;

    private int call(Account u, String url, Object body, String key) throws Exception {
        guard.resetRateLimit(u.id());
        var res = postJson(url, u, body, key).andReturn().getResponse();
        assertTrue(res.getStatus() < 500, url + " " + res.getStatus() + " " + res.getContentAsString());
        return res.getStatus();
    }

    private int answer(Account u, long session) throws Exception {
        return call(u, "/api/writing/sessions/" + session + "/answer", Map.of("text", "my idea"), null);
    }

    private int submit(Account u, long session) throws Exception {
        return call(u, "/api/writing/sessions/" + session + "/submit", Map.of("finalText", "I agree with online learning."), UUID.randomUUID().toString());
    }

    @Test
    void everyWriterAtOnceNeverDeadlocksNorChargesTwice() throws Exception {
        var pool = Executors.newFixedThreadPool(7);
        int accepted = 0;
        try {
            for (int round = 0; round < ROUNDS; round++) {
                var u = student(QUOTA);
                long bank = bank(true);
                long q = writingQuestion(bank);
                long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
                guard.resetRateLimit(u.id());
                long s = idOf(postJson("/api/writing/sessions", u, Map.of("questionId", q, "attemptId", attempt)).andExpect(status().isCreated()), "sessionId");
                var go = new CountDownLatch(1);
                boolean closeAttempt = round % 2 == 0;
                List<Callable<Integer>> tasks = List.of(
                        () -> answer(u, s),
                        () -> call(u, "/api/writing/sessions/" + s + "/draft", Map.of(), null),
                        () -> submit(u, s),
                        () -> submit(u, s),
                        () -> closeAttempt ? call(u, "/api/attempts/" + attempt + "/submit", Map.of("answers", List.of()), null) : 0,
                        () -> { tx.executeWithoutResult(t -> updater.applyFollowup(s, false, "why?")); return 0; },
                        () -> { tx.executeWithoutResult(t -> updater.applyDraft(s, "nháp")); return 0; });
                List<Future<Integer>> running = new ArrayList<>();
                for (var t : tasks) {
                    running.add(pool.submit(() -> { go.await(); return t.call(); }));
                }
                go.countDown();
                List<Integer> codes = new ArrayList<>();
                for (var f : running) {
                    codes.add(f.get(30, TimeUnit.SECONDS));
                }
                int ok = (codes.get(2) == 202 ? 1 : 0) + (codes.get(3) == 202 ? 1 : 0);
                assertTrue(ok <= 1, "hai lần nộp cùng được nhận: " + codes);
                accepted += ok;
                assertEquals(ok, count("select count(*) from ai_jobs where session_id = ? and kind = 'WRITING_GRADE'", s), codes.toString());
                assertEquals(QUOTA - ok, balance(u), codes.toString());
                if (ok == 1) {
                    assertEquals(1, count("select count(*) from writing_sessions where id = ? and status = 'SUBMITTED' and grade_job_id is not null "
                            + "and submitted_at is not null", s), codes.toString());
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertTrue(accepted > 0, "vòng nào cũng bị từ chối thì test không chứng minh được gì");
    }

    @Test
    void submitThenLateAnswerOrDraftIsRefusedWithoutReopening() throws Exception {
        for (String step : List.of("answer", "draft")) {
            var u = student(QUOTA);
            long s = newSession(u, writingQuestion(bank(true)));
            int late = LockRace.run(tx, jdbc, () -> {
                assertEquals(202, submit(u, s));
                return null;
            }, () -> call(u, "/api/writing/sessions/" + s + "/" + step, step.equals("answer") ? Map.of("text", "late") : Map.of(), null));
            assertEquals(409, late, step);
            assertEquals("SUBMITTED", jdbc.queryForObject("select status from writing_sessions where id = ?", String.class, s));
            assertEquals(1, count("select count(*) from ai_jobs where session_id = ?", s));
        }
    }

    /** Người lạ dò mã phiên: 404 ngay cả khi chủ phiên đang giữ khóa, tức là câu khóa có lọc user_id. */
    @Test
    void strangerGets404WithoutWaitingOnTheOwnersLock() throws Exception {
        var owner = student(QUOTA);
        var stranger = student(QUOTA);
        long s = newSession(owner, writingQuestion(bank(true)));
        tx.executeWithoutResult(t -> {
            jdbc.queryForList("select id from writing_sessions where id = ? for update", s);
            for (String step : List.of("answer", "draft", "submit")) {
                int code = CompletableFuture.supplyAsync(() -> {
                    try {
                        return step.equals("submit") ? submit(stranger, s)
                                : call(stranger, "/api/writing/sessions/" + s + "/" + step, step.equals("answer") ? Map.of("text", "x") : Map.of(), null);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).orTimeout(10, TimeUnit.SECONDS).join();
                assertEquals(404, code, step);
            }
        });
        assertEquals(QUOTA, balance(stranger));
    }
}
