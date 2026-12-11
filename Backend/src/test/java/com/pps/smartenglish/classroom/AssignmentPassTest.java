package com.pps.smartenglish.classroom;

import com.pps.smartenglish.classroom.service.ClassService;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.VideoReflexTestSupport;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-177: bài giao có Video phản xạ chỉ xong khi có lượt đạt; nộp chưa đạt là NOT_PASSED ở tiến độ, kết quả của tôi và danh sách của tôi. */
class AssignmentPassTest extends VideoReflexTestSupport {

    private record Fx(long classId, long bank, Account teacher) {}

    private ResultActions call(HttpMethod method, String url, Account who, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, who.accessToken());
    }

    /** Lớp có một bộ giao; video=true: bộ có một câu SPEAKING biến thể VIDEO_SHORT, ngược lại một câu trắc nghiệm thường. */
    private Fx fixture(boolean video) throws Exception {
        long c = insert("courses", Map.of("slug", "pass-" + UUID.randomUUID(), "title", "Khóa giao bài", "status", "PUBLISHED",
                "delivery_mode", "CLASS_BASED", "sequential", false));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED", "sort_order", 0));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit A", "is_free_trial", false, "status", "PUBLISHED", "sort_order", 0));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "Bộ giao", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        if (video) {
            reflexQuestion(bank, "VIDEO_SHORT", "{\"at\":45,\"prompt\":\"What did you do after school?\"}");
        } else {
            insert("questions", Map.of("bank_id", bank, "type", "CHOICE_ONE", "prompt", "Câu thường"));
        }
        long cls = insert("classes", Map.of("course_id", c, "name", "Lớp " + UUID.randomUUID().toString().substring(0, 4),
                "starts_on", LocalDate.now(ClassService.VN).minusDays(10), "ends_on", LocalDate.now(ClassService.VN).plusDays(60), "mode", "ONLINE", "capacity", 20));
        var teacher = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", teacher.id());
        teacher = login(teacher.email(), PASSWORD);
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(), LocalDate.now(ClassService.VN).minusDays(10));
        return new Fx(cls, bank, teacher);
    }

    private Account enrolled(Fx f) throws Exception {
        var s = student(10);
        long course = jdbc.queryForObject("select course_id from classes where id = ?", Long.class, f.classId());
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00')",
                s.id(), course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                f.classId(), course, s.id(), course + ":" + s.id());
        return s;
    }

    /** Giao bộ, học viên làm và nộp bài trống; trả {assignmentId, attemptId}. */
    private long[] assignAndSubmit(Fx f, Account s) throws Exception {
        var body = Map.of("bankId", f.bank(), "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString());
        long asg = idOf(call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments", f.teacher(), body).andExpect(status().isCreated()), "id");
        long attempt = idOf(call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments/" + asg + "/start", s, null).andExpect(status().isOk()), "id");
        postJson("/api/attempts/" + attempt + "/submit", s, Map.of("answers", List.of())).andExpect(status().isOk());
        return new long[] {asg, attempt};
    }

    private void expectStatus(Fx f, Account s, long asg, String expected) throws Exception {
        String base = "/api/classes/" + f.classId() + "/assignments/" + asg;
        call(HttpMethod.GET, base + "/progress", f.teacher(), null).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].status").value(expected));
        call(HttpMethod.GET, base + "/mine", s, null).andExpect(jsonPath("$.status").value(expected));
        call(HttpMethod.GET, "/api/me/assignments", s, null).andExpect(jsonPath("$[0].myStatus").value(expected));
    }

    @Test
    void submittedReflexAttemptBelowThresholdIsNotPassed() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s); // câu video bỏ trống: 0 điểm
        expectStatus(f, s, ids[0], "NOT_PASSED");
    }

    @Test
    void reflexAttemptReachingThresholdCountsAsSubmitted() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        jdbc.update("update student_answers set credit = 0.8 where attempt_id = ?", ids[1]);
        jdbc.update("update student_exercise_attempts set score = 0.8 where id = ?", ids[1]);
        expectStatus(f, s, ids[0], "SUBMITTED");
    }

    @Test
    void attemptStillWaitingForAiIsNotJudgedYet() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        jdbc.update("update student_answers set credit = null where attempt_id = ?", ids[1]);
        expectStatus(f, s, ids[0], "SUBMITTED");
    }

    @Test
    void bankWithoutVideoKeepsOldRule() throws Exception {
        var f = fixture(false);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s); // điểm 0 nhưng bộ không có câu video: vẫn là đã nộp
        expectStatus(f, s, ids[0], "SUBMITTED");
    }

    @Test
    void writingStepInAssignedAttemptIsNotCharged() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        var body = Map.of("bankId", f.bank(), "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString());
        long asg = idOf(call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments", f.teacher(), body).andExpect(status().isCreated()), "id");
        long attempt = idOf(call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments/" + asg + "/start", s, null).andExpect(status().isOk()), "id");
        long q = jdbc.queryForObject("select id from questions where bank_id = ?", Long.class, f.bank());
        writeOnce(s, q, attempt).andExpect(status().isAccepted()); // D-130: bài giao không trừ lượt
        assertEquals(10, balance(s));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ? and charged = true", attempt));
    }

    private String base(Fx f, long asg) {
        return "/api/classes/" + f.classId() + "/assignments/" + asg;
    }

    /** Làm lại: start rồi nộp bài trống (câu video 0 điểm); trả id lượt mới. */
    private long retry(Fx f, Account s, long asg) throws Exception {
        long attempt = idOf(call(HttpMethod.POST, base(f, asg) + "/start", s, null).andExpect(status().isOk()), "id");
        postJson("/api/attempts/" + attempt + "/submit", s, Map.of("answers", List.of())).andExpect(status().isOk());
        return attempt;
    }

    private void passAttempt(long attempt) {
        jdbc.update("update student_answers set credit = 0.9 where attempt_id = ?", attempt);
        jdbc.update("update student_exercise_attempts set score = 0.9 where id = ?", attempt);
    }

    @Test
    void notPassedAttemptCanBeRetriedAndBestAttemptCounts() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        call(HttpMethod.GET, base(f, ids[0]) + "/mine", s, null).andExpect(jsonPath("$.status").value("NOT_PASSED")).andExpect(jsonPath("$.retriesLeft").value(3));
        long second = retry(f, s, ids[0]);
        assertEquals(true, second != ids[1]);
        call(HttpMethod.GET, base(f, ids[0]) + "/mine", s, null).andExpect(jsonPath("$.retriesLeft").value(2));
        call(HttpMethod.GET, "/api/me/assignments", s, null).andExpect(jsonPath("$[0].myRetriesLeft").value(2));
        assertEquals(0, count("select count(*) from ai_jobs where attempt_id in (?, ?) and charged = true", ids[1], second)); // D-130

        passAttempt(second);
        expectStatus(f, s, ids[0], "SUBMITTED");
        call(HttpMethod.GET, base(f, ids[0]) + "/progress", f.teacher(), null).andExpect(jsonPath("$[0].attemptId").value(second));
        call(HttpMethod.GET, base(f, ids[0]) + "/mine", s, null).andExpect(jsonPath("$.retriesLeft").doesNotExist());
        call(HttpMethod.POST, base(f, ids[0]) + "/start", s, null).andExpect(status().isConflict()); // đã có lượt đạt
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments", f.teacher(), null)
                .andExpect(jsonPath("$[0].submitted").value(1)).andExpect(jsonPath("$[0].notPassed").value(0));
    }

    @Test
    void retriesStopAfterTheConfiguredMaximum() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        for (int i = 0; i < 3; i++) {
            retry(f, s, ids[0]);
        }
        call(HttpMethod.GET, base(f, ids[0]) + "/mine", s, null).andExpect(jsonPath("$.status").value("NOT_PASSED")).andExpect(jsonPath("$.retriesLeft").value(0));
        call(HttpMethod.POST, base(f, ids[0]) + "/start", s, null).andExpect(status().isConflict());
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/assignments", f.teacher(), null)
                .andExpect(jsonPath("$[0].submitted").value(0)).andExpect(jsonPath("$[0].notPassed").value(1));
    }

    @Test
    void noRetryAfterTheDeadlineAndLateKeepsItsFlag() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        jdbc.update("update assignments set due_at = ? where id = ?", java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)), ids[0]);
        jdbc.update("update student_exercise_attempts set submitted_at = ? where id = ?", java.sql.Timestamp.from(Instant.now().minus(30, ChronoUnit.MINUTES)), ids[1]);
        expectStatus(f, s, ids[0], "LATE_NOT_PASSED");
        call(HttpMethod.GET, base(f, ids[0]) + "/mine", s, null).andExpect(jsonPath("$.retriesLeft").value(0));
        call(HttpMethod.POST, base(f, ids[0]) + "/start", s, null).andExpect(status().isConflict());
    }

    @Test
    void bankWithoutVideoStillSubmitsOnlyOnce() throws Exception {
        var f = fixture(false);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        call(HttpMethod.POST, base(f, ids[0]) + "/start", s, null).andExpect(status().isConflict());
    }
}
