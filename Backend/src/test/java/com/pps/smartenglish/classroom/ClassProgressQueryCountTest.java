package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.SqlCounter;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Checklist N+1 (FR-CLS-05, FR-ASG-02, FR-ASG-03): số câu SQL của danh sách lớp, bảng tiến độ lớp và "bài của tôi" không phụ thuộc
 * số lớp, số bài giao. Dữ liệu trộn mọi loại bài giao để mọi nhánh đều chạy.
 */
@Import(SqlCounter.class)
class ClassProgressQueryCountTest extends AiTestSupport {

    private static final Instant PAST = Instant.now().minus(3, ChronoUnit.DAYS);

    /** Bộ câu hỏi dùng chung cho các lớp của một khóa, mỗi vòng một bộ mỗi loại. */
    private record Banks(long normal, long writing, long qWriting, long speaking, long qSpeaking, long video, long videoGroup, long videoQ,
                         long forced, long forcedQ, long targeted) {}

    private record Fx(Account teacher, List<Long> classes, Account s1, long firstClass) {}

    private long bank(long topic, String playback) {
        var cols = new HashMap<String, Object>(Map.of("topic_id", topic, "title", "Bộ " + UUID.randomUUID().toString().substring(0, 4),
                "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        if (playback != null) {
            cols.put("playback_mode", playback);
        }
        return insert("question_banks", cols);
    }

    private long plainQuestion(long bank, Long group) {
        var cols = new HashMap<String, Object>(Map.of("bank_id", bank, "type", "CHOICE_ONE", "prompt", "Câu"));
        if (group != null) {
            cols.put("group_id", group);
        }
        return insert("questions", cols);
    }

    private Banks banks(long topic) {
        long writing = bank(topic, null);
        long speaking = bank(topic, null);
        long video = bank(topic, null);
        long group = insert("question_groups", Map.of("bank_id", video, "sort_order", 0, "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 300));
        long forced = bank(topic, "LOCKED");
        long normal = bank(topic, null);
        long targeted = bank(topic, null);
        plainQuestion(normal, null);
        plainQuestion(targeted, null);
        return new Banks(normal, writing, writingQuestion(writing), speaking,
                question(speaking, "SPEAKING", 1, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}"),
                video, group, plainQuestion(video, group), forced, plainQuestion(forced, null), targeted);
    }

    private Account member(long cls, long course) throws Exception {
        var s = student(3);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', "
                + "TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00') on conflict do nothing", s.id(), course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                cls, course, s.id(), course + ":" + s.id());
        return s;
    }

    private long assignment(long cls, long bank, Long question, String type, Instant due, long teacher, boolean forced) {
        var cols = new HashMap<String, Object>(Map.of("class_id", cls, "bank_id", bank, "due_at", Timestamp.from(due), "status", "ACTIVE",
                "created_by", teacher, "forced_listening", forced));
        if (question != null) {
            cols.put("question_id", question);
            cols.put("question_type", type);
        }
        return insert("assignments", cols);
    }

    private long attempt(Account s, long bank, long asg, int score, int max, String resultMode) {
        return insert("student_exercise_attempts", Map.of("user_id", s.id(), "bank_id", bank, "assignment_id", asg,
                "submitted_at", Timestamp.from(PAST.minus(1, ChronoUnit.DAYS)), "score", score, "max_score", max, "result_mode", resultMode));
    }

    private void override(String column, long id, Integer score, long teacher) {
        jdbc.update("insert into grade_overrides (" + column + ", score, comment, graded_by, graded_at) values (?, ?, 'Tốt', ?, CURRENT_TIMESTAMP)",
                id, score, teacher);
    }

    /** s1 nộp hầu hết, s2 đạt bộ Video và nhận bài giao riêng, còn lại chưa nộp. */
    private void round(long cls, Banks b, int i, long teacher, Account s1, Account s2) {
        Instant due = PAST.plus(i, ChronoUnit.MINUTES);

        long normal = assignment(cls, b.normal(), null, null, due, teacher, false);
        override("attempt_id", attempt(s1, b.normal(), normal, 1, 4, "FULL"), 3, teacher);

        long writing = assignment(cls, b.writing(), b.qWriting(), "WRITING", due, teacher, false);
        long session = insert("writing_sessions", Map.of("user_id", s1.id(), "question_id", b.qWriting(), "turns", "[]", "status", "SUBMITTED",
                "assignment_id", writing, "submitted_at", Timestamp.from(PAST.minus(1, ChronoUnit.DAYS))));
        jdbc.update("update writing_sessions set grade_job_id = ? where id = ?", insert("ai_jobs", Map.of("user_id", s1.id(),
                "kind", "WRITING_GRADE", "status", "DONE", "output", "{\"scorePercent\":70}", "session_id", session)), session);
        override("writing_session_id", session, null, teacher);

        long speaking = assignment(cls, b.speaking(), b.qSpeaking(), "SPEAKING", due, teacher, false);
        long sub = insert("speaking_submissions", Map.of("user_id", s1.id(), "question_id", b.qSpeaking(), "status", "GRADED",
                "object_key", "k/" + UUID.randomUUID(), "max_seconds", 60, "max_bytes", 1000, "upload_expires_at", Timestamp.from(PAST),
                "result", "{\"overall\":5.5}", "assignment_id", speaking, "submitted_at", Timestamp.from(Instant.now())));
        override("speaking_submission_id", sub, 6, teacher);

        long video = assignment(cls, b.video(), null, null, due, teacher, false);
        attempt(s1, b.video(), video, 0, 1, "FULL"); // chưa đạt
        long passed = attempt(s2, b.video(), video, 1, 1, "FULL");
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, passed) values (?, ?, true)", passed, b.videoGroup());

        long forced = assignment(cls, b.forced(), null, null, due, teacher, true);
        long listened = attempt(s1, b.forced(), forced, 1, 1, "COUNT_ONLY");
        jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) values (?, ?, true)", listened, b.forcedQ());
        jdbc.update("insert into forced_listening_rules (scope_key, bank_id, assignment_id, play_limit, pass_pct_total, hint_every_n, wrong_threshold) "
                + "values (?, ?, ?, 2, 50, 1, 1)", "A:" + forced, b.forced(), forced);

        long targeted = assignment(cls, b.targeted(), null, null, Instant.now().plus(2, ChronoUnit.DAYS).plus(i, ChronoUnit.MINUTES), teacher, false);
        jdbc.update("insert into assignment_targets (assignment_id, user_id) values (?, ?)", targeted, s2.id());
    }

    private Fx fixture(int classCount, int rounds) throws Exception {
        long course = insert("courses", Map.of("slug", "np-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "delivery_mode", "CLASS_BASED", "sequential", false));
        long lv = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED", "sort_order", 0));
        long topic = insert("topics", Map.of("level_id", lv, "title", "Unit", "is_free_trial", false, "status", "PUBLISHED", "sort_order", 0));
        long lesson = insert("lessons", Map.of("topic_id", topic, "type", "THEORY", "title", "Bài giảng", "status", "PUBLISHED"));
        var banks = new ArrayList<Banks>();
        for (int i = 0; i < rounds; i++) {
            banks.add(banks(topic));
        }
        var tu = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", tu.id());
        var teacher = login(tu.email(), PASSWORD);
        var classes = new ArrayList<Long>();
        Account first = null;
        for (int c = 0; c < classCount; c++) {
            long cls = insert("classes", Map.of("course_id", course, "name", "Lớp " + c, "starts_on", LocalDate.now(ClassService.VN).minusDays(10),
                    "ends_on", LocalDate.now(ClassService.VN).plusDays(60), "mode", "ONLINE", "capacity", 20));
            jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(),
                    LocalDate.now(ClassService.VN).minusDays(10));
            var s1 = member(cls, course);
            var s2 = member(cls, course);
            jdbc.update("insert into lesson_progress (user_id, lesson_id, completed_at) values (?, ?, CURRENT_TIMESTAMP)", s1.id(), lesson);
            long session = insert("class_sessions", Map.of("class_id", cls, "kind", "GROUP", "mode", "ONLINE", "starts_at", Timestamp.from(PAST),
                    "ends_at", Timestamp.from(PAST.plus(1, ChronoUnit.HOURS)), "taught_by", teacher.id(), "created_by", teacher.id()));
            jdbc.update("insert into attendance_marks (session_id, user_id, status, marked_by, marked_at) values (?, ?, 'ABSENT', ?, CURRENT_TIMESTAMP)",
                    session, s2.id(), teacher.id());
            for (int i = 0; i < rounds; i++) {
                round(cls, banks.get(i), i, teacher.id(), s1, s2);
            }
            classes.add(cls);
            first = first == null ? s1 : first;
        }
        return new Fx(teacher, classes, first, classes.get(0));
    }

    private record Measured(long queries, JsonNode body) {}

    private Measured measure(String url, Account who) throws Exception {
        getJson(url, who).andExpect(status().isOk()); // khởi động
        SqlCounter.reset();
        var res = getJson(url, who).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Measured(SqlCounter.count(), json.readTree(res));
    }

    @Test
    void queryCountsDoNotGrowWithClassesOrAssignments() throws Exception {
        var small = fixture(2, 2);
        var big = fixture(6, 6);
        var teaching = List.of(measure("/api/teaching/classes", small.teacher()), measure("/api/teaching/classes", big.teacher()));
        var board = List.of(measure("/api/classes/" + small.firstClass() + "/progress", small.teacher()),
                measure("/api/classes/" + big.firstClass() + "/progress", big.teacher()));
        var mine = List.of(measure("/api/me/assignments", small.s1()), measure("/api/me/assignments", big.s1()));
        System.out.printf("[n+1] teaching %d -> %d; board %d -> %d; mine %d -> %d%n", teaching.get(0).queries(), teaching.get(1).queries(),
                board.get(0).queries(), board.get(1).queries(), mine.get(0).queries(), mine.get(1).queries());

        // Kết quả theo vòng: mỗi vòng s1 có 4 bài nộp, 1 chưa đạt; s2 đạt 1, còn lại quá hạn hoặc chưa đến hạn.
        for (var m : teaching) {
            m.body().forEach(c -> assertEquals("50 1", c.get("avgLessonPercent").asInt() + " " + c.get("laggingCount").asInt()));
        }
        assertEquals("[2,0,8,2,0] 100;[6,2,0,0,2] 53", counts(board.get(0).body()));
        assertEquals("[18,6,0,0,6] 53;[6,0,24,6,0] 100", counts(board.get(1).body()));
        assertEquals(10, mine.get(0).body().size());
        assertEquals(30, mine.get(1).body().size());

        assertEquals(teaching.get(0).queries(), teaching.get(1).queries(), "danh sách lớp");
        assertEquals(board.get(0).queries(), board.get(1).queries(), "bảng tiến độ lớp");
        assertEquals(mine.get(0).queries(), mine.get(1).queries(), "bài của tôi");
    }

    private static String counts(JsonNode board) {
        var out = new ArrayList<String>();
        board.get("students").forEach(x -> {
            var v = new ArrayList<String>();
            x.get("assignments").forEach(n -> v.add(n.asText()));
            out.add("[" + String.join(",", v) + "] " + x.get("avgPercent"));
        });
        java.util.Collections.sort(out);
        return String.join(";", out);
    }

}
