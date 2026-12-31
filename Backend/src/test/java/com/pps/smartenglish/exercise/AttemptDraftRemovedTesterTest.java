package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.exercise.service.AttemptTimeoutJob;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import com.pps.smartenglish.support.ThreadSqlCounter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester #301 mục 1: nháp có câu đã bỏ ở mọi loại lượt; client gửi câu lạ vẫn 400; số truy vấn của đường gọi dày. */
@Import(MutableClockConfig.class)
@TestPropertySource(properties = ThreadSqlCounter.PROPERTY)
class AttemptDraftRemovedTesterTest extends ListeningTestSupport {

    @Autowired MutableClock clock;
    @Autowired AttemptTimeoutJob timeoutJob;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private void archive(long q) {
        jdbc.update("update questions set archived_at = CURRENT_TIMESTAMP where id = ?", q);
    }

    private void draft(Account u, long attempt, List<?> answers) throws Exception {
        put("/api/attempts/" + attempt + "/draft", u, Map.of("answers", answers)).andExpect(status().isOk());
    }

    private static Map<String, Object> pick(long q, long choice) {
        return Map.of("questionId", q, "answer", Map.of("choiceId", choice));
    }

    /** Đặt giờ cho lượt rồi cho job nộp khi đã quá hạn. */
    private void timeout(long attempt) {
        jdbc.update("update student_exercise_attempts set time_limit_sec = 60, resumed_at = coalesce(resumed_at, started_at) where id = ?", attempt);
        clock.set(Instant.now().plusSeconds(200));
        timeoutJob.tick();
    }

    private void expectScore(long attempt, double score, double max) {
        var row = jdbc.queryForMap("select submitted_at, score, max_score from student_exercise_attempts where id = ?", attempt);
        assertTrue(row.get("submitted_at") != null, "lượt phải được nộp");
        assertEquals(score, ((Number) row.get("score")).doubleValue());
        assertEquals(max, ((Number) row.get("max_score")).doubleValue());
    }

    private int savedAnswers(Account u, long attempt) throws Exception {
        return get("/api/attempts/" + attempt + "/progress", u, 200).path("answers").size();
    }

    @Test
    void everyQuestionRemovedStillSettlesWithZeroOfZero() throws Exception {
        var w = world("FREE", null);
        var u = student(0);
        long a = startAttempt(u, w);
        draft(u, a, answers(w, true, true, true, true));
        for (long q : w.q()) {
            archive(q);
        }
        assertEquals(0, savedAnswers(u, a));
        timeout(a);
        expectScore(a, 0, 0);
        get("/api/attempts/" + a, u, 200);
    }

    @Test
    void lockedByCheckThenArchivedIsNotPinnedBackOnTime() throws Exception {
        var w = world("FREE", null);
        var u = student(0);
        long a = startAttempt(u, w);
        draft(u, a, answers(w, true, true));
        postJson("/api/attempts/" + a + "/questions/" + w.q()[0] + "/check", u, Map.of("answer", Map.of("choiceId", w.right()[0])))
                .andExpect(status().isOk());
        archive(w.q()[0]); // câu đã Kiểm tra thì CMS từ chối xóa (409), chỉ lưu trữ được
        assertEquals(1, savedAnswers(u, a));
        // đúng giờ, client đã tải lại nên chỉ gửi câu còn lại: câu đã khóa bằng Kiểm tra không được chen vào lại
        postJson("/api/attempts/" + a + "/submit", u, Map.of("answers", List.of(pick(w.q()[1], w.right()[1])))).andExpect(status().isOk());
        expectScore(a, 1, 3);
    }

    @Test
    void extraPracticeAttemptDropsArchivedQuestion() throws Exception {
        long c = insert("courses", Map.of("slug", "ext-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "sequential", false));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "sort_order", 1, "is_free_trial", false, "status", "PUBLISHED"));
        long b = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        for (int i = 0; i < 20; i++) {
            long q = question(b, "CHOICE_ONE", i + 1, "Đề", "{}", "{}");
            insert("question_choices", Map.of("question_id", q, "label", "B", "content", "đúng", "is_correct", true));
            insert("question_choices", Map.of("question_id", q, "label", "A", "content", "sai", "is_correct", false));
        }
        var u = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00')",
                u.id(), c);
        long a = idOf(postJson("/api/me/courses/" + c + "/extra-practice/attempts", u, Map.of("scope", "CHALLENGE", "topicId", t))
                .andExpect(status().isCreated()), "id");
        var picked = jdbc.queryForList("select aq.question_id q, c.id c from attempt_questions aq join question_choices c on c.question_id = aq.question_id "
                + "and c.is_correct where aq.attempt_id = ?", a);
        assertTrue(picked.size() >= 2);
        draft(u, a, picked.stream().map(r -> pick((Long) r.get("q"), (Long) r.get("c"))).toList());
        archive((Long) picked.get(0).get("q"));
        assertEquals(picked.size() - 1, savedAnswers(u, a));
        timeout(a);
        expectScore(a, picked.size() - 1, picked.size() - 1);
        get("/api/attempts/" + a, u, 200);
    }

    @Test
    void singlePartAttemptDropsArchivedQuestion() throws Exception {
        var w = world("LOCKED", null);
        var u = student(0);
        long a = idOf(postJson("/api/banks/" + w.bank() + "/attempts", u, Map.of("partIds", List.of(w.g1()))).andExpect(status().isCreated()), "id");
        draft(u, a, answers(w, true, true));
        archive(w.q()[0]);
        assertEquals(1, savedAnswers(u, a));
        // câu của phần khác trong cùng bộ vẫn là câu lạ
        put("/api/attempts/" + a + "/draft", u, Map.of("answers", List.of(pick(w.q()[2], w.right()[2])))).andExpect(status().isBadRequest());
        timeout(a);
        expectScore(a, 1, 1);
    }

    @Test
    void assignedAttemptDropsArchivedQuestion() throws Exception {
        var w = world("FREE", null);
        jdbc.update("update courses set delivery_mode = 'CLASS_BASED' where id = ?", w.course());
        var today = LocalDate.now(ClassService.VN);
        long cls = insert("classes", Map.of("course_id", w.course(), "name", "Lớp", "starts_on", today.minusDays(1), "ends_on", today.plusDays(60),
                "mode", "ONLINE", "capacity", 20));
        var teacher = withRole("TEACHER");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(), today.minusDays(2));
        var u = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00')",
                u.id(), w.course());
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                cls, w.course(), u.id(), w.course() + ":" + u.id());
        String base = "/api/classes/" + cls + "/assignments";
        long asg = idOf(postJson(base, teacher, new HashMap<>(Map.of("bankId", w.bank(), "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString())))
                .andExpect(status().isCreated()), "id");
        long a = idOf(postJson(base + "/" + asg + "/start", u, Map.of()).andExpect(status().isOk()), "id");
        draft(u, a, answers(w, true, true, false));
        archive(w.q()[1]);
        assertEquals(2, savedAnswers(u, a));
        timeout(a);
        expectScore(a, 1, 3);
        send(MockMvcRequestBuilders.get(base + "/" + asg + "/mine"), u.accessToken()).andExpect(status().isOk());
    }

    @Test
    void finalizedVideoQuizWithArchivedQuestionStillSubmits() throws Exception {
        var w = world("FREE", null);
        jdbc.update("update question_groups set audio_asset_id = null, transcript_html = null, video_youtube_id = 'dQw4w9WgXcQ', video_duration_sec = 10 where id = ?", w.g1());
        var u = student(0);
        long a = startAttempt(u, w);
        String api = "/api/attempts/" + a;
        for (double pos = 0; pos <= 10; pos += 5) {
            jdbc.update("update attempt_video_groups set first_report_at = current_timestamp - interval '1000 seconds', "
                    + "last_report_at = current_timestamp - interval '5 seconds' where attempt_id = ?", a);
            postJson(api + "/video-progress", u, Map.of("groupId", w.g1(), "position", pos)).andExpect(status().isOk());
        }
        postJson(api + "/groups/" + w.g1() + "/video-quiz", u, Map.of("answers", answers(w, true, true))).andExpect(status().isOk())
                .andExpect(jsonPath("$.finalized").value(true));
        draft(u, a, answers(w, true, true, true));
        archive(w.q()[0]);
        assertEquals(2, savedAnswers(u, a));
        timeout(a);
        expectScore(a, 2, 3); // một câu video còn lại + một câu thường; câu cuối bỏ trống
        get(api, u, 200);
        send(MockMvcRequestBuilders.get(api + "/video-quiz"), u.accessToken()).andExpect(status().isOk());
    }

    @Test
    void questionOfAnotherBankIsStillRejected() throws Exception {
        var w = world("FREE", null);
        var other = world("FREE", null);
        var u = student(0);
        long a = startAttempt(u, w);
        var foreign = Map.of("answers", List.of(pick(other.q()[0], other.right()[0])));
        put("/api/attempts/" + a + "/draft", u, foreign).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.*").isNotEmpty());
        postJson("/api/attempts/" + a + "/submit", u, foreign).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from student_answers where attempt_id = ?", a));
    }

    private interface Call { void run() throws Exception; }

    private static long sql(Call c) throws Exception {
        ThreadSqlCounter.reset();
        c.run();
        return ThreadSqlCounter.count();
    }

    /** Lưu nháp gọi vài giây một lần mỗi học viên: số câu SQL không được tăng theo số câu hỏi hay do lọc nháp. */
    @Test
    void draftAndProgressQueryCountsStayFlat() throws Exception {
        var w = world("FREE", null);
        var u = student(0);
        long a = startAttempt(u, w);
        long empty = sql(() -> savedAnswers(u, a));
        draft(u, a, answers(w, true));
        long save1 = sql(() -> draft(u, a, answers(w, true)));
        long read1 = sql(() -> savedAnswers(u, a));
        for (int i = 0; i < 30; i++) {
            question(w.bank(), "CHOICE_ONE", 10 + i, "Thêm", "{}", "{}");
        }
        long save2 = sql(() -> draft(u, a, answers(w, true, true, true, true)));
        long read2 = sql(() -> savedAnswers(u, a));
        assertEquals(save1, save2);
        assertEquals(read1, read2);
        assertTrue(read1 <= empty + 4, "nạp bộ câu để lọc chỉ thêm vài câu SQL cố định: " + empty + " -> " + read1);
    }
}
