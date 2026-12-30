package com.pps.smartenglish.classroom;

import com.pps.smartenglish.classroom.service.ClassService;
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

/** D-177 (tester): số liệu "đã nộp" của bài giao có Video phải khớp giữa danh sách bài giao (recipientCounts) và tiến độ từng học viên. */
class D177AssignmentTesterTest extends VideoReflexTestSupport {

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


    /** Học viên nộp lượt chưa đạt: tiến độ ghi NOT_PASSED (chưa xong) thì danh sách bài giao của giáo viên không được đếm là đã nộp/xong. */
    @Test
    void teacherListCountDoesNotCountNotPassedAsDone() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        String base = "/api/classes/" + f.classId() + "/assignments";
        call(HttpMethod.GET, base + "/" + ids[0] + "/progress", f.teacher(), null).andExpect(jsonPath("$[0].status").value("NOT_PASSED"));
        call(HttpMethod.GET, base, f.teacher(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].recipients").value(1))
                .andExpect(jsonPath("$[0].submitted").value(0));
    }

    /** Học viên khác lớp không xem được tiến độ hay kết quả bài giao (NOT_PASSED không mở đường mới). */
    @Test
    void outsiderCannotReadProgressOrMine() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        var outsider = student(1);
        String base = "/api/classes/" + f.classId() + "/assignments/" + ids[0];
        int p = call(HttpMethod.GET, base + "/progress", outsider, null).andReturn().getResponse().getStatus();
        int m = call(HttpMethod.GET, base + "/mine", outsider, null).andReturn().getResponse().getStatus();
        org.junit.jupiter.api.Assertions.assertTrue(p == 403 || p == 404, "progress " + p);
        org.junit.jupiter.api.Assertions.assertTrue(m == 403 || m == 404, "mine " + m);
    }

    /** Bộ có Video (lượt chọn qua VideoAssignmentPass): sửa điểm không đổi aiScore. */
    @Test
    void videoBankAiScoreStaysMachineScoreAfterTeacherGrade() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        String base = "/api/classes/" + f.classId() + "/assignments/" + ids[0];
        call(HttpMethod.PUT, base + "/attempts/" + ids[1] + "/grade", f.teacher(), Map.of("score", 0.5)).andExpect(status().isCreated());
        call(HttpMethod.GET, base + "/progress", f.teacher(), null)
                .andExpect(jsonPath("$[0].aiScore").value(0.0)).andExpect(jsonPath("$[0].finalScore").value(0.5));
        call(HttpMethod.GET, base + "/mine", s, null)
                .andExpect(jsonPath("$.aiScore").value(0.0)).andExpect(jsonPath("$.finalScore").value(0.5));
    }

    /** Đạt/Chưa đạt của bộ có Video theo điểm sửa mới nhất, aiScore vẫn là điểm máy. */
    @Test
    void videoBankPassFollowsLatestTeacherScore() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        int max = jdbc.queryForObject("select max_score from student_exercise_attempts where id = ?", Integer.class, ids[1]);
        String base = "/api/classes/" + f.classId() + "/assignments/" + ids[0];
        for (var step : new Object[][] {{max, "SUBMITTED"}, {0, "NOT_PASSED"}}) {
            call(HttpMethod.PUT, base + "/attempts/" + ids[1] + "/grade", f.teacher(), Map.of("score", step[0])).andExpect(status().isCreated());
            double fin = ((Integer) step[0]).doubleValue();
            call(HttpMethod.GET, base + "/progress", f.teacher(), null).andExpect(jsonPath("$[0].status").value(step[1]))
                    .andExpect(jsonPath("$[0].aiScore").value(0.0)).andExpect(jsonPath("$[0].finalScore").value(fin));
            call(HttpMethod.GET, base + "/mine", s, null).andExpect(jsonPath("$.status").value(step[1]))
                    .andExpect(jsonPath("$.aiScore").value(0.0)).andExpect(jsonPath("$.finalScore").value(fin));
        }
    }

    private ResultActions start(Fx f, long asg, Account s) throws Exception {
        return call(HttpMethod.POST, "/api/classes/" + f.classId() + "/assignments/" + asg + "/start", s, null);
    }

    private long submitBlank(Account s, long attempt) throws Exception {
        postJson("/api/attempts/" + attempt + "/submit", s, Map.of("answers", List.of())).andExpect(status().isOk());
        return attempt;
    }

    private void markPassed(long attempt) {
        jdbc.update("update student_answers set credit = 0.8 where attempt_id = ?", attempt);
        jdbc.update("update student_exercise_attempts set score = 0.8 where id = ?", attempt);
    }

    /** Hai yêu cầu làm lại đồng thời chỉ tạo một lượt mở. */
    @Test
    void concurrentRetryCreatesOneAttempt() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var go = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Integer> task = () -> { go.await(); return start(f, ids[0], s).andReturn().getResponse().getStatus(); };
            var a = pool.submit(task);
            var b = pool.submit(task);
            go.countDown();
            org.junit.jupiter.api.Assertions.assertTrue(a.get() == 200 && b.get() == 200 || a.get() == 409 || b.get() == 409, a.get() + "/" + b.get());
        } finally {
            pool.shutdown();
        }
        org.junit.jupiter.api.Assertions.assertEquals(1, count("select count(*) from student_exercise_attempts where assignment_id = ? and submitted_at is null", ids[0]));
    }

    /** Đã đạt thì không làm lại; học viên đã rời lớp thì 404; học viên khác lớp 404. */
    @Test
    void retryBlockedWhenPassedOrLeftClassOrOutsider() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        var outsider = student(1);
        start(f, ids[0], outsider).andExpect(status().isNotFound());
        markPassed(ids[1]);
        start(f, ids[0], s).andExpect(status().isConflict());

        var s2 = enrolled(f);
        long a2 = idOf(start(f, ids[0], s2).andExpect(status().isOk()), "id");
        submitBlank(s2, a2);
        jdbc.update("update class_members set status = 'WITHDRAWN' where class_id = ? and user_id = ?", f.classId(), s2.id());
        start(f, ids[0], s2).andExpect(status().isNotFound());
    }

    /** Lượt làm lại vẫn là bài giao: bước Viết không trừ lượt chấm (D-130). */
    @Test
    void retryAttemptWritingStepIsNotCharged() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        long[] ids = assignAndSubmit(f, s);
        long retry = idOf(start(f, ids[0], s).andExpect(status().isOk()), "id");
        org.junit.jupiter.api.Assertions.assertNotEquals(ids[1], retry);
        long q = jdbc.queryForObject("select id from questions where bank_id = ?", Long.class, f.bank());
        writeOnce(s, q, retry).andExpect(status().isAccepted());
        org.junit.jupiter.api.Assertions.assertEquals(10, balance(s));
        org.junit.jupiter.api.Assertions.assertEquals(0, count("select count(*) from ai_jobs where attempt_id = ? and charged = true", retry));
    }

    /** Nhiều lượt: lượt 1 chưa đạt, lượt 2 đạt. Danh sách, tiến độ bài, của tôi, danh sách của tôi và tiến độ lớp cùng nói đã xong. */
    @Test
    void threePlacesAgreeAcrossMultipleAttempts() throws Exception {
        var f = fixture(true);
        var s = enrolled(f);
        var other = enrolled(f); // lượt chưa đạt, chưa làm lại
        long[] ids = assignAndSubmit(f, s);
        long o1 = idOf(start(f, ids[0], other).andExpect(status().isOk()), "id");
        submitBlank(other, o1);
        long retry = submitBlank(s, idOf(start(f, ids[0], s).andExpect(status().isOk()), "id"));
        markPassed(retry);
        String base = "/api/classes/" + f.classId() + "/assignments";
        call(HttpMethod.GET, base, f.teacher(), null).andExpect(jsonPath("$[0].recipients").value(2))
                .andExpect(jsonPath("$[0].submitted").value(1)).andExpect(jsonPath("$[0].notPassed").value(1));
        call(HttpMethod.GET, base + "/" + ids[0] + "/progress", f.teacher(), null)
                .andExpect(jsonPath("$[?(@.userId == " + s.id() + ")].status").value("SUBMITTED"))
                .andExpect(jsonPath("$[?(@.userId == " + s.id() + ")].attemptId").value((int) retry))
                .andExpect(jsonPath("$[?(@.userId == " + other.id() + ")].status").value("NOT_PASSED"));
        call(HttpMethod.GET, base + "/" + ids[0] + "/mine", s, null).andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.attemptId").value((int) retry));
        call(HttpMethod.GET, "/api/me/assignments", s, null).andExpect(jsonPath("$[0].myStatus").value("SUBMITTED"));
        call(HttpMethod.GET, "/api/classes/" + f.classId() + "/progress", f.teacher(), null)
                .andExpect(jsonPath("$.students[?(@.userId == " + s.id() + ")].assignments.submitted").value(1))
                .andExpect(jsonPath("$.students[?(@.userId == " + s.id() + ")].assignments.notPassed").value(0))
                .andExpect(jsonPath("$.students[?(@.userId == " + other.id() + ")].assignments.notPassed").value(1));
        start(f, ids[0], s).andExpect(status().isConflict()); // đã đạt: hết đường làm lại
    }
}
