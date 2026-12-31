package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.SqlCounter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * Tester #303: danh sách lớp, bảng tiến độ, tiến độ từng bài và "bài được giao" phải khớp nhau trên dữ liệu trộn ngẫu nhiên (hạt cố định):
 * nhiều khóa, học viên học nhiều lớp, đủ loại bài, bài hủy, người nhận riêng, học viên rời lớp, id bài nộp trùng số giữa các loại.
 */
@Import(SqlCounter.class)
class ClassProgressTesterTest extends AiTestSupport {

    private static final Timestamp PAST = ts("2026-03-01T00:00:00Z");
    private static final Timestamp FUTURE = ts("2099-03-01T00:00:00Z");
    private static final String[] TYPES = {"SET", "WRITING", "SPEAKING", "VIDEO", "FORCED"};

    private final Random rnd = new Random(303);
    private final Map<String, Long> nextId = new HashMap<>();
    private long idBase;

    private static Timestamp ts(String at) {
        return Timestamp.from(Instant.parse(at));
    }

    private record Course(long id, long topic, List<Long> lessons) {}

    private record Asg(long id, long cls, String type, boolean active, List<Long> recipients) {}

    /** Các bảng bài nộp dùng chung một dãy id để điểm sửa của loại này không được lẫn sang loại kia. */
    private long insertWithId(String table, Map<String, Object> cols) {
        var all = new HashMap<>(cols);
        long id = nextId.merge(table, 1L, Long::sum) + idBase;
        all.put("id", id);
        String names = String.join(",", all.keySet());
        String marks = all.keySet().stream().map(k -> k.equals("turns") || k.equals("result") ? "cast(? as jsonb)" : "?").reduce((a, b) -> a + "," + b).orElseThrow();
        jdbc.update("insert into " + table + " (" + names + ") values (" + marks + ")", all.values().toArray());
        // DB dùng chung giữa các lớp test: đẩy sequence theo để dòng chèn sau vẫn có id lớn nhất (nhiều test lấy max(id))
        jdbc.queryForObject("select setval(pg_get_serial_sequence(?, 'id'), ?)", Long.class, table, id);
        return id;
    }

    private Course course(int units) {
        long c = insert("courses", Map.of("slug", "np-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "delivery_mode", "CLASS_BASED", "sequential", false));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED", "sort_order", 0));
        var lessons = new ArrayList<Long>();
        for (int i = 0; i < units; i++) {
            long t = insert("topics", Map.of("level_id", lv, "title", "Unit " + i, "is_free_trial", false, "status", "PUBLISHED", "sort_order", i));
            lessons.add(insert("lessons", Map.of("topic_id", t, "type", "THEORY", "title", "Bài", "status", "PUBLISHED")));
        }
        // bộ được giao nằm ở unit cuối để không che vị trí học do bài giảng quyết định
        long last = insert("topics", Map.of("level_id", lv, "title", "Bài tập", "is_free_trial", false, "status", "PUBLISHED", "sort_order", 99));
        return new Course(c, last, lessons);
    }

    private long newClass(Course c, long teacher) {
        var today = LocalDate.now(ClassService.VN);
        long cls = insert("classes", Map.of("course_id", c.id(), "name", "Lớp", "starts_on", today.minusDays(10), "ends_on", today.plusDays(60), "mode", "ONLINE", "capacity", 99));
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher, today.minusDays(10));
        return cls;
    }

    private void join(long cls, Course c, long user, String status) {
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                cls, c.id(), user, status, "ACTIVE".equals(status) ? c.id() + ":" + user : null);
    }

    private Asg assign(Course c, long cls, String type, List<Long> members, List<Long> outsiders, long teacher) {
        var bankCols = new HashMap<String, Object>(Map.of("topic_id", c.topic(), "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        if (type.equals("FORCED")) {
            bankCols.put("playback_mode", "LOCKED");
        }
        long bank = insert("question_banks", bankCols);
        Long group = type.equals("VIDEO") ? insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 300)) : null;
        long q = type.equals("WRITING") ? writingQuestion(bank)
                : question(bank, type.equals("SPEAKING") ? "SPEAKING" : "CHOICE_ONE", 1, "Câu", type.equals("SPEAKING") ? "{\"part\":1,\"prompt\":\"x\"}" : "{}", "{}");
        if (group != null) {
            jdbc.update("update questions set group_id = ? where id = ?", group, q);
        }
        boolean ai = type.equals("WRITING") || type.equals("SPEAKING");
        boolean active = rnd.nextInt(6) > 0;
        var cols = new HashMap<String, Object>(Map.of("class_id", cls, "bank_id", bank, "due_at", rnd.nextInt(3) == 0 ? FUTURE : PAST,
                "status", active ? "ACTIVE" : "CANCELLED", "created_by", teacher, "forced_listening", type.equals("FORCED")));
        if (ai) {
            cols.put("question_id", q);
            cols.put("question_type", type);
        }
        long id = insert("assignments", cols);
        var recipients = new ArrayList<>(members);
        if (rnd.nextInt(3) == 0 && !members.isEmpty()) { // giao riêng, kể cả cho người đã rời lớp
            recipients.retainAll(members.subList(0, 1 + rnd.nextInt(members.size())));
            recipients.addAll(outsiders);
            recipients.forEach(u -> jdbc.update("insert into assignment_targets (assignment_id, user_id) values (?, ?)", id, u));
        }
        if (type.equals("FORCED") && rnd.nextBoolean()) {
            jdbc.update("insert into forced_listening_rules (scope_key, bank_id, assignment_id, play_limit, pass_pct_total, hint_every_n, wrong_threshold) values (?, ?, ?, 2, ?, 1, 1)",
                    "A:" + id, bank, id, 40 + rnd.nextInt(50));
        }
        var writers = new ArrayList<>(members);
        writers.addAll(outsiders);
        for (long u : writers) {
            for (int n = rnd.nextInt(4); n > 0; n--) {
                submission(type, id, bank, q, group, u, teacher);
            }
        }
        return new Asg(id, cls, type, active, recipients);
    }

    private void submission(String type, long asg, long bank, long q, Long group, long user, long teacher) {
        var at = ts("2026-0" + (1 + rnd.nextInt(6)) + "-10T00:00:0" + rnd.nextInt(10) + "Z");
        long id;
        String column;
        if (type.equals("WRITING")) {
            id = insertWithId("writing_sessions", Map.of("user_id", user, "question_id", q, "turns", "[]", "status", rnd.nextInt(5) == 0 ? "ACTIVE" : "SUBMITTED",
                    "assignment_id", asg, "submitted_at", at));
            String state = List.of("DONE", "DONE", "FAILED", "RUNNING").get(rnd.nextInt(4)); // RUNNING: không ai nhặt trong lúc test
            var job = new HashMap<String, Object>(Map.of("user_id", user, "kind", "WRITING_GRADE", "status", state, "session_id", id));
            if (state.equals("DONE")) {
                job.put("output", "{\"scorePercent\":" + rnd.nextInt(101) + "}");
            }
            jdbc.update("update writing_sessions set grade_job_id = ? where id = ?", insert("ai_jobs", job), id);
            column = "writing_session_id";
        } else if (type.equals("SPEAKING")) {
            // chỉ một lượt nói còn hiệu lực cho mỗi bài và học viên (uq_speaking_assignment_submitted)
            boolean live = jdbc.queryForObject("select count(*) from speaking_submissions where assignment_id = ? and user_id = ? and status in ('GRADED', 'GRADING')",
                    Integer.class, asg, user) > 0;
            String state = live ? "FAILED" : List.of("GRADED", "GRADED", "GRADING", "FAILED", "UNCLEAR", "EXPIRED").get(rnd.nextInt(6));
            var cols = new HashMap<String, Object>(Map.of("user_id", user, "question_id", q, "status", state, "object_key", "k/" + UUID.randomUUID(),
                    "max_seconds", 60, "max_bytes", 1000, "upload_expires_at", PAST, "assignment_id", asg, "submitted_at", at));
            if (state.equals("GRADED")) {
                cols.put("result", "{\"overall\":" + rnd.nextInt(19) / 2.0 + "}");
            }
            id = insertWithId("speaking_submissions", cols);
            column = "speaking_submission_id";
        } else {
            int score = rnd.nextInt(5);
            var cols = new HashMap<String, Object>(Map.of("user_id", user, "bank_id", bank, "assignment_id", asg, "score", score, "max_score", 4,
                    "result_mode", type.equals("FORCED") || rnd.nextInt(6) == 0 ? "COUNT_ONLY" : "FULL", "completes_bank", rnd.nextInt(4) > 0));
            if (rnd.nextInt(5) > 0) {
                cols.put("submitted_at", at);
            }
            if (rnd.nextInt(3) == 0) {
                cols.put("machine_score", rnd.nextInt(5));
            }
            id = insertWithId("student_exercise_attempts", cols);
            jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) values (?, ?, ?)", id, q, rnd.nextBoolean());
            if (group != null) {
                jdbc.update("insert into attempt_video_groups (attempt_id, group_id, passed) values (?, ?, ?)", id, group, rnd.nextBoolean());
            }
            column = "attempt_id";
        }
        for (int n = rnd.nextInt(3); n > 0; n--) {
            Integer score = rnd.nextInt(4) == 0 ? null : (Integer) rnd.nextInt(5);
            jdbc.update("insert into grade_overrides (" + column + ", score, comment, graded_by, graded_at) values (?, ?, ?, ?, ?)", id,
                    score, score == null || rnd.nextBoolean() ? type + id : null, teacher, PAST);
        }
    }

    private JsonNode get(String url, Account who) throws Exception {
        return json.readTree(getJson(url, who).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private Account teacher() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", u.id());
        return login(u.email(), PASSWORD);
    }

    /** Dòng trạng thái -> ô đếm của bảng tiến độ. */
    private static int bucket(String status) {
        return switch (status) {
            case "SUBMITTED" -> 0;
            case "LATE" -> 1;
            case "OVERDUE" -> 2;
            case "NOT_PASSED", "LATE_NOT_PASSED" -> 4;
            default -> 3;
        };
    }

    @Test
    void classListBoardAssignmentAndStudentViewsAgreeOnMixedData() throws Exception {
        idBase = 700_000_000;
        var teacher = teacher();
        var other = teacher();
        var students = new ArrayList<Account>();
        for (int i = 0; i < 12; i++) {
            students.add(student(0));
        }
        var a = course(4);
        var b = course(3);
        var noLessons = course(0);
        var courses = List.of(a, b, noLessons);
        for (var s : students) {
            for (var c : courses) {
                int done = rnd.nextInt(c.lessons().size() + 1);
                c.lessons().subList(0, done).forEach(l -> jdbc.update(
                        "insert into lesson_progress (user_id, lesson_id, completed_at) values (?, ?, CURRENT_TIMESTAMP)", s.id(), l));
            }
        }
        jdbc.update("insert into course_lag_thresholds (course_id, overdue_assignments, absences, units_behind, min_avg_percent) values (?, 6, 2, 1, 50)", a.id());
        // hai lớp cùng khóa a, khóa b chung học viên với cả hai, khóa không bài giảng, một lớp trống, một lớp của người khác
        var members = new LinkedHashMap<Long, List<Long>>();
        var courseOf = new HashMap<Long, Course>();
        Object[][] plan = {{a, 0, 5}, {a, 5, 9}, {b, 2, 8}, {noLessons, 0, 3}, {a, 0, 0}, {b, 8, 12}};
        var classIds = new ArrayList<Long>();
        for (int i = 0; i < plan.length; i++) {
            var c = (Course) plan[i][0];
            long cls = newClass(c, i == 5 ? other.id() : teacher.id());
            var ids = students.subList((int) plan[i][1], (int) plan[i][2]).stream().map(Account::id).toList();
            ids.forEach(u -> join(cls, c, u, "ACTIVE"));
            classIds.add(cls);
            members.put(cls, ids);
            courseOf.put(cls, c);
        }
        long leaver = students.get(10).id();
        join(classIds.get(0), a, leaver, "WITHDRAWN");
        var all = new ArrayList<Asg>();
        for (long cls : classIds) {
            var outsiders = cls == classIds.get(0) ? List.of(leaver) : List.<Long>of();
            for (int i = 0; i < 10; i++) {
                all.add(assign(courseOf.get(cls), cls, TYPES[i % 5], members.get(cls), outsiders, cls == classIds.get(5) ? other.id() : teacher.id()));
            }
            for (long u : members.get(cls)) {
                for (int i = 0; i < 3; i++) {
                    var start = ts("2026-02-0" + (1 + i) + "T00:00:00Z");
                    long session = insert("class_sessions", Map.of("class_id", cls, "kind", "GROUP", "mode", "ONLINE", "starts_at", start, "ends_at", FUTURE,
                            "taught_by", teacher.id(), "created_by", teacher.id(), "status", rnd.nextInt(4) == 0 ? "CANCELLED" : "SCHEDULED"));
                    jdbc.update("insert into attendance_marks (session_id, user_id, status, marked_by, marked_at) values (?, ?, ?, ?, CURRENT_TIMESTAMP)", session, u,
                            List.of("PRESENT", "LATE", "ABSENT", "ABSENT", "EXCUSED").get(rnd.nextInt(5)), teacher.id());
                }
            }
        }

        var dump = new TreeMap<String, JsonNode>();
        var list = get("/api/teaching/classes", teacher);
        dump.put("list", list);
        assertEquals(5, list.size(), "không thấy lớp của giáo viên khác");
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/classes/" + classIds.get(5) + "/progress"), teacher.accessToken())
                .andExpect(status().isNotFound());

        Map<Long, Map<Long, String>> statuses = new HashMap<>(); // bài -> học viên -> trạng thái
        Map<Long, Map<Long, int[]>> counted = new HashMap<>(); // lớp -> học viên -> ô đếm
        for (var asg : all) {
            var rows = get("/api/classes/" + asg.cls() + "/assignments/" + asg.id() + "/progress", asg.cls() == classIds.get(5) ? other : teacher);
            dump.put("asg" + asg.id(), rows);
            var got = new ArrayList<Long>();
            for (var r : rows) {
                long u = r.get("userId").asLong();
                got.add(u);
                statuses.computeIfAbsent(asg.id(), k -> new HashMap<>()).put(u, r.get("status").asText());
                if (asg.active()) {
                    counted.computeIfAbsent(asg.cls(), k -> new HashMap<>()).computeIfAbsent(u, k -> new int[5])[bucket(r.get("status").asText())]++;
                }
                if (r.hasNonNull("comment")) { // nhận xét mang tên loại và id bài nộp: lẫn loại là lộ ngay
                    assertEquals(asg.type() + r.get("attemptId").asLong(), r.get("comment").asText());
                }
            }
            assertEquals(asg.recipients().stream().sorted().toList(), got, "người nhận bài " + asg);
        }
        for (var view : list) {
            long cls = view.get("id").asLong();
            var board = get("/api/classes/" + cls + "/progress", teacher).get("students");
            dump.put("board" + cls, board);
            assertEquals(members.get(cls).size(), board.size());
            int lagging = 0;
            double percent = 0;
            for (var s : board) {
                lagging += s.get("lagging").asBoolean() ? 1 : 0;
                percent += s.get("lessonPercent").asInt();
                var cells = new ArrayList<Integer>();
                for (String k : List.of("submitted", "late", "overdue", "pending", "notPassed")) {
                    cells.add(s.get("assignments").get(k).asInt());
                }
                int[] want = counted.getOrDefault(cls, Map.of()).getOrDefault(s.get("userId").asLong(), new int[5]);
                assertEquals(java.util.Arrays.stream(want).boxed().toList(), cells, "lớp " + cls + " học viên " + s.get("userId"));
            }
            assertEquals(lagging, view.get("laggingCount").asInt(), "lớp " + cls);
            if (board.isEmpty() || courseOf.get(cls).lessons().isEmpty()) {
                assertTrue(view.get("avgLessonPercent").isNull());
            } else {
                assertEquals(Math.round(percent / board.size()), view.get("avgLessonPercent").asLong(), "lớp " + cls);
            }
        }
        for (var s : students) {
            var mine = get("/api/me/assignments", s);
            dump.put("mine" + s.id(), mine);
            for (var m : mine) {
                assertEquals(statuses.get(m.get("id").asLong()).get(s.id()), m.get("myStatus").asText(), "bài " + m.get("id") + " học viên " + s.id());
            }
        }
        String out = System.getProperty("tester.dump"); // đối chiếu JSON với bản khác của code trên cùng dữ liệu
        if (out != null) {
            Files.writeString(Path.of(out), json.writerWithDefaultPrettyPrinter().writeValueAsString(dump));
        }
    }

    /** Cửa sổ 50 bài tính riêng từng lớp: lớp có 60 bài mới hơn không được đẩy bài của lớp kia ra ngoài. */
    @Test
    void assignmentWindowIsPerClass() throws Exception {
        var teacher = teacher();
        var c = course(1);
        var s1 = student(0);
        var s2 = student(0);
        long old = newClass(c, teacher.id());
        long busy = newClass(c, teacher.id());
        join(old, c, s1.id(), "ACTIVE");
        join(busy, c, s2.id(), "ACTIVE");
        jdbc.update("insert into course_lag_thresholds (course_id, overdue_assignments, absences, units_behind, min_avg_percent) values (?, 3, 9, 9, 0)", c.id());
        long bank = insert("question_banks", Map.of("topic_id", c.topic(), "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        for (int i = 0; i < 63; i++) {
            insert("assignments", Map.of("class_id", i < 3 ? old : busy, "bank_id", bank, "due_at", PAST, "status", "ACTIVE", "created_by", teacher.id()));
        }
        assertEquals(3, get("/api/classes/" + old + "/progress", teacher).at("/students/0/assignments/overdue").asInt());
        assertEquals(50, get("/api/classes/" + busy + "/progress", teacher).at("/students/0/assignments/overdue").asInt());
        for (var v : get("/api/teaching/classes", teacher)) {
            assertEquals(1, v.get("laggingCount").asInt());
        }
    }

    /** Danh sách rỗng không được sinh "in ()"; khóa thêm vào chỉ được thêm số câu SQL cố định mỗi khóa. */
    @Test
    void emptyListsWorkAndCostPerExtraCourseIsFixed() throws Exception {
        assertEquals(0, get("/api/teaching/classes", teacher()).size());
        var nobody = student(0);
        assertEquals(0, get("/api/me/assignments", nobody).size());
        assertEquals(0, get("/api/me/writing", nobody).get("data").size());
        assertEquals(0, get("/api/me/speaking", nobody).get("data").size());
        var lonely = teacher();
        long empty = newClass(course(0), lonely.id());
        assertEquals(0, get("/api/classes/" + empty + "/progress", lonely).get("students").size());
        assertEquals(1, get("/api/teaching/classes", lonely).size());

        long[] sql = new long[3];
        for (int n = 0; n < 3; n++) {
            var t = teacher();
            for (int i = 0; i < 1 + n * 2; i++) {
                var c = course(2);
                join(newClass(c, t.id()), c, student(0).id(), "ACTIVE");
            }
            get("/api/teaching/classes", t);
            SqlCounter.reset();
            get("/api/teaching/classes", t);
            sql[n] = SqlCounter.count();
        }
        System.out.println("[tester] teaching theo số khóa 1/3/5: " + java.util.Arrays.toString(sql));
        assertEquals(sql[1] - sql[0], sql[2] - sql[1]);
        assertTrue((sql[1] - sql[0]) / 2 <= 5, "mỗi khóa thêm " + (sql[1] - sql[0]) / 2 + " câu");
    }
}
