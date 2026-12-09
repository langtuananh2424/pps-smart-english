package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.speaking.EngineModels.Transcript;
import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import com.pps.smartenglish.ai.speaking.SpeakingEngineException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester (#28, D-183, D-197, D-198): tiền/lượt, quyền, đầu vào và chỗ ghép job engine ↔ job chấm bộ của Luyện phản xạ nói.
 * Cần Docker (Testcontainers PostgreSQL 17): chạy trên CI.
 */
class SpeakingReflexTesterTest extends VideoReflexTestSupport {

    private static final String PAYLOAD = "{\"prompt\":\"What is your name?\",\"maxSeconds\":20}";

    @Autowired FakeSpeakingEngineClient engine;

    private long reflexQ(long bank, int order) {
        return question(bank, "SPEAKING_REFLEX", order, "What is your name?", PAYLOAD, null);
    }

    private long permitId(Account u, long q, long attempt) throws Exception {
        long id = idOf(permit(u, q, attempt).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(6));
        guard.resetRateLimit(u.id());
        return id;
    }

    private long answer(Account u, long q, long attempt) throws Exception {
        long id = permitId(u, q, attempt);
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of("reflexMs", 1200)).andExpect(status().isAccepted());
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions submit(Account u, long attempt) throws Exception {
        return postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of()));
    }

    private int setJobs(long attempt) {
        return count("select count(*) from ai_jobs where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);
    }

    // ---------- Tiền và lượt ----------

    @Test
    void secondSubmitIsRejectedAndDoesNotChargeAgain() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        answer(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        submit(u, attempt).andExpect(status().isConflict());
        assertEquals(9, balance(u));
        assertEquals(1, setJobs(attempt));
    }

    @Test
    void concurrentSubmitsChargeExactlyOnce() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        answer(u, q, attempt);
        var pool = Executors.newFixedThreadPool(4);
        var go = new CountDownLatch(1);
        List<Future<Integer>> codes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            codes.add(pool.submit(() -> {
                go.await();
                return submit(u, attempt).andReturn().getResponse().getStatus();
            }));
        }
        go.countDown();
        int ok = 0;
        for (var f : codes) {
            ok += f.get() == 200 ? 1 : 0;
        }
        pool.shutdown();
        assertEquals(1, ok);
        assertEquals(9, balance(u));
        assertEquals(1, setJobs(attempt));
    }

    /** Né phí: xin quyền tải cho mọi câu, nộp lượt rỗng (không trừ), rồi mới xác nhận bản ghi để được chấm engine. */
    @Test
    void completingARecordingAfterTheAttemptIsSubmittedIsRejected() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = permitId(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        assertEquals(10, balance(u)); // chưa có câu nào được xác nhận
        var res = postJson("/api/speaking/submissions/" + s + "/complete", u, Map.of("reflexMs", 900)).andReturn().getResponse();
        assertNotEquals(202, res.getStatus());
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ?", attempt));
        assertEquals(10, balance(u));
    }

    /**
     * Mọi câu đều im lặng: Cam không chấm câu nào ("không chấm"), nên theo D-48 (không chấm thì không trừ) và D-198 ("trừ 1 lượt" đi kèm
     * "Cam chấm đúng ý cả bộ") lượt phải được hoàn. Hiện code trừ 1 lượt và job bộ xong với graded=0. Cần Opus/chủ dự án xác nhận cách hiểu.
     */
    @Test
    void setWhereEveryAnswerIsSilentEndsWithoutCharge() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q1 = reflexQ(bank, 1);
        long q2 = reflexQ(bank, 2);
        long attempt = startAttempt(u, bank);
        engine.setTranscript(new Transcript("", List.of()));
        answer(u, q1, attempt);
        answer(u, q2, attempt);
        submit(u, attempt).andExpect(status().isOk());
        runner.runDueNow();
        runner.runDueNow();
        assertEquals(0, fake.calls());
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ? and status in ('PENDING', 'RUNNING')", attempt));
        assertEquals(10, balance(u));
    }

    // ---------- Chỗ ghép job engine ↔ job bộ ----------

    @Test
    void engineFailureOnOneQuestionDoesNotBlockTheSetJob() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q1 = reflexQ(bank, 1);
        long q2 = reflexQ(bank, 2);
        long attempt = startAttempt(u, bank);
        long s1 = answer(u, q1, attempt);
        long s2 = answer(u, q2, attempt);
        submit(u, attempt).andExpect(status().isOk());
        engine.failNext(1, new SpeakingEngineException(false, "engine down", null));
        runner.runDueNow();
        runner.runDueNow();
        assertEquals("DONE", jdbc.queryForObject("select status from ai_jobs where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", String.class, attempt));
        assertEquals(1, fake.calls());
        assertEquals(1, count("select count(*) from speaking_submissions where id in (?, ?) and status = 'GRADED'", s1, s2)); // một câu chấm được, một câu "chưa chấm được"
        assertEquals(0, count("select count(*) from student_answers where attempt_id = ? and credit is null", attempt));
        assertEquals(1, count("select count(*) from student_answers where attempt_id = ? and ai_fail_reason is not null", attempt));
        assertEquals(9, balance(u));
    }

    /**
     * Job bộ hết thời gian chờ (deferMax 15 phút) khi job engine của một câu còn chạy: job bộ chốt phần đã có. Khi job engine về sau,
     * câu đó có kết quả GRADED có reflex nhưng chưa có overall nên AttemptAiScores trả credit null: câu treo "đang chấm" mãi.
     */
    @Test
    void engineResultArrivingAfterTheSetJobGaveUpStillScoresTheQuestion() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        answer(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        jdbc.update("update ai_jobs set run_after = now() + interval '1 hour' where attempt_id = ? and kind = 'SPEAKING_GRADE'", attempt);
        jdbc.update("update ai_jobs set created_at = created_at - interval '16 minutes' where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);
        runner.runDueNow(); // job bộ hết chờ, chốt khi bản ghi còn GRADING
        jdbc.update("update ai_jobs set run_after = now() where attempt_id = ? and kind = 'SPEAKING_GRADE'", attempt);
        runner.runDueNow(); // engine về muộn
        assertNotNull(jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", BigDecimal.class, attempt, q));
    }

    // ---------- Quyền theo bản ghi ----------

    @Test
    void reflexQuestionCannotBeAttachedToOwnAttemptOfAnotherBank() throws Exception {
        var u = student(10);
        long bankA = bank(true);
        long qa = reflexQ(bankA, 1);
        long bankB = bank(true);
        reflexQ(bankB, 1);
        long attemptB = startAttempt(u, bankB);
        int code = permit(u, qa, attemptB).andReturn().getResponse().getStatus();
        assertNotEquals(201, code);
        assertEquals(0, count("select count(*) from speaking_submissions where attempt_id = ?", attemptB));
    }

    @Test
    void draftOrLockedReflexSetCannotBeStarted() throws Exception {
        var u = student(10);
        long draft = bank(true);
        reflexQ(draft, 1);
        jdbc.update("update question_banks set status = 'DRAFT' where id = ?", draft);
        int d = postJson("/api/banks/" + draft + "/attempts", u, Map.of()).andReturn().getResponse().getStatus();
        long locked = bank(false); // topic khóa, học viên chưa có quyền khóa
        reflexQ(locked, 1);
        int l = postJson("/api/banks/" + locked + "/attempts", u, Map.of()).andReturn().getResponse().getStatus();
        assertEquals(true, d == 403 || d == 404, "draft: " + d);
        assertEquals(true, l == 403 || l == 404, "locked: " + l);
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id = ?", u.id()));
    }

    @Test
    void anotherLearnerCannotSubmitOrReadMyReflexAttempt() throws Exception {
        var owner = student(10);
        var other = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(owner, bank);
        answer(owner, q, attempt);
        submit(other, attempt).andExpect(status().isNotFound());
        assertEquals(10, balance(owner));
        assertEquals(10, balance(other));
        assertEquals(0, setJobs(attempt));
    }

    // ---------- Đầu vào reflexMs ----------

    @Test
    void nonNumericOrOverflowingReflexMsIsA400AndCreatesNoJob() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = permitId(u, q, attempt);
        for (Object bad : List.of("abc", "NaN", 99_999_999_999L, true)) {
            guard.resetRateLimit(u.id());
            int code = postJson("/api/speaking/submissions/" + s + "/complete", u, Map.of("reflexMs", bad)).andReturn().getResponse().getStatus();
            assertEquals(400, code, "reflexMs=" + bad);
        }
        assertEquals("AWAITING_UPLOAD", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, s));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ?", attempt));
    }

    @Test
    void reflexMsIsIgnoredForNormalSpeakingQuestions() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = question(bank, "SPEAKING", 1, "Talk", "{\"part\":1,\"prompt\":\"Do you like music?\"}", null);
        long attempt = startAttempt(u, bank);
        long id = idOf(permit(u, q, attempt).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(12));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of("reflexMs", 500)).andExpect(status().isAccepted());
        assertEquals(0, count("select count(*) from speaking_submissions where id = ? and reflex_ms is not null", id));
    }

    // ---------- CMS: luật bộ chỉ kiểm lúc xuất bản ----------

    private Account admin() throws Exception {
        var a = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", a.id());
        return login(a.email(), PASSWORD);
    }

    private int cmsAdd(Account admin, long bank, Map<String, Object> body) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/admin/cms/banks/" + bank + "/questions").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), admin.accessToken()).andReturn().getResponse().getStatus();
    }

    /** Bộ đã xuất bản (5 câu phản xạ) vẫn thêm được câu dạng khác hoặc câu thứ 11: luật D-183 bị lách sau khi xuất bản. */
    @Test
    void publishedReflexSetCannotBeMixedOrGrownPastTheLimitAfterPublishing() throws Exception {
        var admin = admin();
        long bank = bank(true); // PUBLISHED
        for (int i = 1; i <= 10; i++) {
            reflexQ(bank, i);
        }
        int mixed = cmsAdd(admin, bank, Map.of("type", "CONNECTIVE_MCQ", "prompt", "Câu " + UUID.randomUUID(),
                "choices", List.of(Map.of("label", "A", "content", "x", "isCorrect", true), Map.of("label", "B", "content", "y", "isCorrect", false))));
        int eleventh = cmsAdd(admin, bank, Map.of("type", "SPEAKING_REFLEX", "prompt", "Where do you live?",
                "payload", Map.of("prompt", "Where do you live?")));
        assertEquals(400, mixed, "thêm câu trắc nghiệm vào bộ phản xạ đã xuất bản");
        assertEquals(400, eleventh, "thêm câu thứ 11 vào bộ phản xạ đã xuất bản");
    }

    @Test
    void cmsRejectsOutOfRangeSecondsAndLongPrompt() throws Exception {
        var admin = admin();
        long bank = bank(true);
        jdbc.update("update question_banks set status = 'DRAFT' where id = ?", bank);
        for (Object sec : List.of(14, 31, -1, 0)) {
            assertEquals(400, cmsAdd(admin, bank, Map.of("type", "SPEAKING_REFLEX", "prompt", "Q", "payload", Map.of("prompt", "Q", "maxSeconds", sec))),
                    "maxSeconds=" + sec);
        }
        assertEquals(400, cmsAdd(admin, bank, Map.of("type", "SPEAKING_REFLEX", "prompt", "Q", "payload", Map.of("prompt", "x".repeat(301)))));
        assertEquals(400, cmsAdd(admin, bank, Map.of("type", "SPEAKING_REFLEX", "prompt", "Q", "payload", Map.of("prompt", "Q", "audioAssetId", 999_999_999))));
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    /** Hồi quy của requireStillValid: bộ thường đã xuất bản vẫn thêm câu bình thường; bộ phản xạ 5 câu không xóa xuống 4. */
    @Test
    void stillValidCheckDoesNotBlockNormalBanksButKeepsReflexMinimum() throws Exception {
        var admin = admin();
        long normal = bank(true);
        question(normal, "CONNECTIVE_MCQ", 1, "Câu cũ", "{}", null);
        assertEquals(201, cmsAdd(admin, normal, Map.of("type", "CONNECTIVE_MCQ", "prompt", "Câu " + UUID.randomUUID(),
                "choices", List.of(Map.of("label", "A", "content", "x", "isCorrect", true), Map.of("label", "B", "content", "y", "isCorrect", false)))));

        long reflex = bank(true);
        long first = reflexQ(reflex, 1);
        for (int i = 2; i <= 5; i++) {
            reflexQ(reflex, i);
        }
        int del = send(MockMvcRequestBuilders.delete("/api/admin/cms/questions/" + first), admin.accessToken()).andReturn().getResponse().getStatus();
        assertEquals(400, del);
        assertEquals(5, count("select count(*) from questions where bank_id = ? and archived_at is null", reflex));
    }

    /**
     * Race mục 1 (sau sửa): job bộ đang RUNNING (vừa được nhận để kiểm còn job engine, sắp hoãn) mà job engine xong đúng lúc đó.
     * onSpeakingGraded thấy job bộ RUNNING nên tự chốt câu KHÔNG có "đúng ý"; job bộ hoãn rồi chạy lại thì awaiting rỗng → hoàn lượt,
     * Cam không chấm câu đã trả lời. Mong đợi: Cam vẫn chấm "đúng ý" và lượt vẫn bị trừ một lần.
     */
    @Test
    void engineFinishingWhileSetJobIsBrieflyRunningDoesNotDropMeaning() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = answer(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        // job bộ vừa được nhận (RUNNING, chưa kịp hoãn)
        jdbc.update("update ai_jobs set status = 'RUNNING', locked_until = now() + interval '5 minutes' where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);
        assertEquals(1, runner.runDueNow()); // chỉ job engine chạy và xong
        // job bộ hoãn (như markDefer) rồi chạy lại
        jdbc.update("update ai_jobs set status = 'PENDING', locked_until = null, run_after = now() where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);
        runner.runDueNow();
        JsonNode r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, s));
        assertEquals("RIGHT", r.path("reflex").path("meaning").asText());
        assertEquals(1, fake.calls());
        assertEquals(9, balance(u));
    }

    /** Mục 2: hoàn lượt khi Cam không chấm câu nào chỉ xảy ra một lần dù job bộ bị chạy lại. */
    @Test
    void refundForEmptySetHappensOnce() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        engine.setTranscript(new Transcript("", List.of()));
        answer(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        runner.runDueNow();
        runner.runDueNow();
        assertEquals(10, balance(u));
        runner.runDueNow(); // không còn job nào: không hoàn thêm
        assertEquals(10, balance(u));
        assertEquals(1, count("select count(*) from ai_quota_ledger where user_id = ? and reason = 'REFUND'", u.id()));
    }

    @Autowired org.springframework.transaction.PlatformTransactionManager txm;

    /**
     * Thứ tự khóa (mục 1 sau sửa): đường hoàn tất job engine (AiJobFinisher.complete → effects → onSpeakingGraded) phải chờ khóa dòng lượt
     * (SELECT ... FOR UPDATE) mà job bộ đang giữ. Ở đây một transaction giả làm job bộ: khóa lượt, chuyển job bộ sang DONE, giữ khóa.
     * Job engine phải bị chặn; sau khi commit, engine đọc lại (READ COMMITTED) thấy DONE và tự chốt câu (credit có giá trị).
     */
    @Test
    void engineCompletionWaitsForTheAttemptLockHeldBySetJobThenSettlesItself() throws Exception {
        var u = student(10);
        long bank = bank(true);
        long q = reflexQ(bank, 1);
        long attempt = startAttempt(u, bank);
        long s = answer(u, q, attempt);
        submit(u, attempt).andExpect(status().isOk());
        jdbc.update("update ai_jobs set run_after = now() + interval '1 hour' where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);

        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Future<?> setJob = pool.submit(() -> new org.springframework.transaction.support.TransactionTemplate(txm).executeWithoutResult(t -> {
            jdbc.queryForList("select id from student_exercise_attempts where id = ? for update", attempt);
            jdbc.update("update ai_jobs set status = 'DONE' where attempt_id = ? and kind = 'REFLEX_SET_GRADE'", attempt);
            locked.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        locked.await();
        Future<Integer> engineRun = pool.submit(() -> runner.runDueNow());
        try {
            engineRun.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
            throw new AssertionError("hoàn tất job engine không chờ khóa lượt");
        } catch (java.util.concurrent.TimeoutException expected) {
            // đang chờ khóa: đúng
        }
        release.countDown();
        setJob.get();
        assertEquals(1, engineRun.get());
        pool.shutdown();
        assertEquals("GRADED", jdbc.queryForObject("select status from speaking_submissions where id = ?", String.class, s));
        assertNotNull(jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", BigDecimal.class, attempt, q));
        JsonNode r = json.readTree(jdbc.queryForObject("select result from speaking_submissions where id = ?", String.class, s));
        assertEquals(true, r.path("overall").isNumber());
    }

    // ---------- Migration V67 và seed ----------

    @Test
    void oldJobKindsAndOldSubmissionsStillFitV67() {
        jdbc.update("insert into ai_task_weights (code, weight) values ('REFLEX_SET', 1) on conflict (code) do nothing");
        assertEquals(1, count("select count(*) from ai_task_weights where code = 'REFLEX_SET'"));
        assertEquals("YES", jdbc.queryForObject("select is_nullable from information_schema.columns where table_name = 'speaking_submissions' and column_name = 'reflex_ms'", String.class));
        String def = jdbc.queryForObject("select pg_get_constraintdef(oid) from pg_constraint where conname = 'ck_ai_jobs_kind'", String.class);
        for (String k : List.of("WRITING_GRADE", "SCAFFOLD_FOLLOWUP", "SCAFFOLD_DRAFT", "REWRITE_GRADE", "SPEAKING_GRADE", "REFLEX_SET_GRADE")) {
            assertEquals(true, def.contains(k), k);
        }
    }

    @Test
    void demoSeedRunsTwiceWithoutDuplicates() throws Exception {
        jdbc.update("insert into courses (slug, title, status) values ('begin', 'Begin', 'PUBLISHED') on conflict (slug) do nothing");
        String sql = new String(new ClassPathResource("db/demo/R__demo_speaking_reflex.sql").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        jdbc.execute(sql);
        jdbc.execute(sql);
        assertEquals(1, count("select count(*) from question_banks where purpose = 'PRACTICE_SET' and title = 'Phản xạ nói: làm quen'"));
        assertEquals(6, count("select count(*) from questions q join question_banks b on b.id = q.bank_id where b.title = 'Phản xạ nói: làm quen' and q.type = 'SPEAKING_REFLEX'"));
        JsonNode p = json.readTree(jdbc.queryForObject("select q.payload::text from questions q join question_banks b on b.id = q.bank_id where b.title = 'Phản xạ nói: làm quen' order by q.sort_order limit 1", String.class));
        assertEquals(30, p.path("maxSeconds").asInt());
    }
}
