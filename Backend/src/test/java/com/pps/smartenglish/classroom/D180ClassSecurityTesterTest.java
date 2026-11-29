package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.ClassService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester đợt #59/#60 (D-180, NFR-SEC-05): phân quyền theo lớp/bản ghi, lịch gộp, ghi chú điểm danh, giới hạn khoảng lịch. */
class D180ClassSecurityTesterTest extends ClassTestBase {

    private record Fx(long course, long a, long b, Account mgr, Account teacherA, Account teacherB, Account assistantA,
                      Account studentA, Account studentA2, Account studentB) {}

    private Fx fx() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long a = newClass(course);
        long b = newClass(course);
        var tA = withRole("TEACHER");
        staffOf(a, tA, "TEACHER");
        var tB = withRole("TEACHER");
        staffOf(b, tB, "TEACHER");
        var asA = withRole("ASSISTANT");
        staffOf(a, asA, "ASSISTANT");
        return new Fx(course, a, b, mgr, tA, tB, asA, memberOf(a, course), memberOf(a, course), memberOf(b, course));
    }

    private static String today(int plus) {
        return LocalDate.now(ClassService.VN).plusDays(plus).toString();
    }

    private String schedule(Account who) throws Exception {
        return call(HttpMethod.GET, "/api/me/schedule?from=" + today(-2) + "&to=" + today(20), who.accessToken(), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Set<Long> ids(String body) throws Exception {
        Set<Long> out = new HashSet<>();
        json.readTree(body).forEach(n -> out.add(n.get("id").asLong()));
        return out;
    }

    private void mark(Account staff, long cls, long session, List<Map<String, Object>> marks) throws Exception {
        call(HttpMethod.PUT, "/api/classes/" + cls + "/sessions/" + session + "/attendance", staff.accessToken(), Map.of("marks", marks))
                .andExpect(status().isOk());
    }

    @Test
    void staffOfClassAGets404OnEverythingOfClassB() throws Exception {
        var f = fx();
        long pastB = createGroup(f.teacherB(), f.b(), at(-600), 60);
        long futureB = createGroup(f.teacherB(), f.b(), at(600), 60);
        String b = "/api/classes/" + f.b();
        for (Account intruder : List.of(f.teacherA(), f.assistantA())) {
            String t = intruder.accessToken();
            call(HttpMethod.GET, b + "/sessions", t, null).andExpect(status().isNotFound());
            postGroup(intruder, f.b(), group(at(900), 60)).andExpect(status().isNotFound());
            call(HttpMethod.PATCH, b + "/sessions/" + futureB, t, Map.of("note", "đã sửa")).andExpect(status().isNotFound());
            call(HttpMethod.POST, b + "/sessions/" + futureB + "/cancel", t, null).andExpect(status().isNotFound());
            call(HttpMethod.GET, b + "/sessions/" + pastB + "/attendance", t, null).andExpect(status().isNotFound());
            call(HttpMethod.PUT, b + "/sessions/" + pastB + "/attendance", t,
                    Map.of("marks", List.of(Map.of("userId", f.studentB().id(), "status", "ABSENT")))).andExpect(status().isNotFound());
            call(HttpMethod.GET, b + "/sessions/" + pastB + "/attendance/history", t, null).andExpect(status().isNotFound());
            call(HttpMethod.GET, b + "/attendance/me", t, null).andExpect(status().isNotFound());
            call(HttpMethod.GET, b, t, null).andExpect(status().isNotFound());
            // đổi lớp trên URL thành lớp mình nhưng giữ id buổi của lớp B
            String a = "/api/classes/" + f.a();
            call(HttpMethod.PATCH, a + "/sessions/" + futureB, t, Map.of("note", "đã sửa")).andExpect(status().isNotFound());
            call(HttpMethod.POST, a + "/sessions/" + futureB + "/cancel", t, null).andExpect(status().isNotFound());
            call(HttpMethod.GET, a + "/sessions/" + pastB + "/attendance", t, null).andExpect(status().isNotFound());
            call(HttpMethod.PUT, a + "/sessions/" + pastB + "/attendance", t,
                    Map.of("marks", List.of(Map.of("userId", f.studentB().id(), "status", "ABSENT")))).andExpect(status().isNotFound());
            call(HttpMethod.GET, a + "/sessions/" + pastB + "/attendance/history", t, null).andExpect(status().isNotFound());
            Set<Long> mine = ids(schedule(intruder));
            assertFalse(mine.contains(pastB) || mine.contains(futureB), "lịch gộp lộ buổi lớp B");
        }
        // buổi lớp B không bị đổi, không có điểm danh
        call(HttpMethod.GET, b + "/sessions?from=" + today(-2) + "&to=" + today(3), f.teacherB().accessToken(), null)
                .andExpect(jsonPath("$[?(@.id==" + futureB + ")].note").value(hasItem(nullValue())))
                .andExpect(jsonPath("$[?(@.id==" + futureB + ")].status").value(hasItem("SCHEDULED")))
                .andExpect(jsonPath("$[?(@.id==" + pastB + ")].marked").value(hasItem(false)));
    }

    @Test
    void studentSeesSessionNoteButNotOthersTutoringOrAttendanceNotes() throws Exception {
        var f = fx();
        var body = group(at(-600), 60);
        body.put("note", "Mang sách Unit 3");
        long s1 = json.readTree(postGroup(f.teacherA(), f.a(), body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get(0).get("id").asLong();
        long otherTutoring = createTutoring(f.mgr(), f.a(), f.studentA2().id(), f.assistantA().id(), at(1200), 60);
        long ownTutoring = createTutoring(f.mgr(), f.a(), f.studentA().id(), f.assistantA().id(), at(1500), 60);
        mark(f.teacherA(), f.a(), s1, List.of(Map.of("userId", f.studentA().id(), "status", "PRESENT", "note", "Riêng tư của A"),
                Map.of("userId", f.studentA2().id(), "status", "ABSENT", "note", "Ốm nằm viện")));

        String st = f.studentA().accessToken();
        String sess = "/api/classes/" + f.a() + "/sessions/" + s1;
        call(HttpMethod.PUT, sess + "/attendance", st, Map.of("marks", List.of(Map.of("userId", f.studentA().id(), "status", "PRESENT"))))
                .andExpect(status().isNotFound());
        call(HttpMethod.GET, sess + "/attendance", st, null).andExpect(status().isNotFound());
        call(HttpMethod.GET, sess + "/attendance/history", st, null).andExpect(status().isNotFound());
        call(HttpMethod.PATCH, sess, st, Map.of("note", "x")).andExpect(status().isNotFound());
        postGroup(f.studentA(), f.a(), group(at(900), 60)).andExpect(status().isNotFound());

        String list = call(HttpMethod.GET, "/api/classes/" + f.a() + "/sessions?from=" + today(-2) + "&to=" + today(20), st, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + s1 + ")].note").value(hasItem("Mang sách Unit 3")))
                .andExpect(jsonPath("$[?(@.id==" + s1 + ")].myStatus").value(hasItem("PRESENT")))
                .andReturn().getResponse().getContentAsString();
        String sched = schedule(f.studentA());
        for (String out : List.of(list, sched)) {
            assertFalse(out.contains("Ốm nằm viện") || out.contains("Riêng tư của A"), "lộ ghi chú điểm danh: " + out);
            assertFalse(out.contains("markedBy"), "SessionView/ScheduleItem có trường của AttendanceRow");
            Set<Long> got = ids(out);
            assertTrue(got.contains(s1) && got.contains(ownTutoring), out);
            assertFalse(got.contains(otherTutoring), "học viên thấy buổi kèm 1-1 của người khác");
        }
        call(HttpMethod.GET, "/api/me/schedule?from=" + today(-2) + "&to=" + today(20), st, null)
                .andExpect(jsonPath("$[*].studentId", everyItem(org.hamcrest.Matchers.anyOf(nullValue(), is((int) f.studentA().id())))))
                .andExpect(jsonPath("$[?(@.id==" + s1 + ")].className").exists())
                .andExpect(jsonPath("$[?(@.id==" + s1 + ")].courseTitle").exists());
        // nhân sự lớp thấy mọi buổi, kể cả kèm 1-1 của từng học viên; học viên lớp khác không thấy gì của lớp A
        assertTrue(ids(schedule(f.teacherA())).containsAll(List.of(s1, otherTutoring, ownTutoring)));
        assertTrue(ids(schedule(f.assistantA())).containsAll(List.of(otherTutoring, ownTutoring)));
        Set<Long> ofB = ids(schedule(f.studentB()));
        assertFalse(ofB.contains(s1) || ofB.contains(otherTutoring) || ofB.contains(ownTutoring));
    }

    @Test
    void adminClassEndpointsNeedClassManage() throws Exception {
        var f = fx();
        long tut = createTutoring(f.mgr(), f.a(), f.studentA().id(), f.assistantA().id(), at(1500), 60);
        assertTrue(tut > 0);
        List<String> gets = List.of("/api/admin/classes/courses", "/api/admin/classes/staff-candidates?role=TEACHER",
                "/api/admin/classes/staff-candidates?role=ASSISTANT", "/api/admin/classes/schedule", "/api/admin/classes/waiting",
                "/api/admin/classes/students/" + f.studentA().id() + "/history", "/api/admin/classes");
        for (Account who : List.of(f.teacherA(), f.assistantA(), f.studentA())) {
            for (String url : gets) {
                call(HttpMethod.GET, url, who.accessToken(), null).andExpect(status().isForbidden());
            }
            call(HttpMethod.POST, "/api/admin/classes/" + f.a() + "/tutoring", who.accessToken(),
                    tutoring(f.studentA().id(), f.assistantA().id(), at(2000), 60)).andExpect(status().isForbidden());
            call(HttpMethod.POST, "/api/admin/classes/" + f.a() + "/members", who.accessToken(), Map.of("userId", f.studentB().id()))
                    .andExpect(status().isForbidden());
        }
        for (String url : List.of("/api/me/schedule", "/api/me/classes/waiting", "/api/admin/classes/courses", "/api/classes/" + f.a() + "/attendance/me")) {
            assertEquals(401, mvc.perform(MockMvcRequestBuilders.get(url)).andReturn().getResponse().getStatus(), url);
        }
        // staff-candidates chỉ trả đúng ba trường; thiếu hoặc sai vai là 400, không 500
        var list = body(call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=TEACHER", f.mgr().accessToken(), null).andExpect(status().isOk()));
        assertTrue(list.size() > 0);
        list.forEach(n -> {
            Set<String> keys = new HashSet<>();
            n.fieldNames().forEachRemaining(keys::add);
            assertEquals(Set.of("userId", "displayName", "email"), keys);
        });
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates", f.mgr().accessToken(), null).andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=teacher", f.mgr().accessToken(), null).andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=STUDENT", f.mgr().accessToken(), null).andExpect(status().isBadRequest());
        // học viên không bao giờ nằm trong danh sách chọn người dạy
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=ASSISTANT", f.mgr().accessToken(), null)
                .andExpect(jsonPath("$[*].userId", not(hasItem((int) f.studentA().id()))));
    }

    @Test
    void scheduleRangeIsAtMost62DaysInclusiveAndBadInputIs400() throws Exception {
        var f = fx();
        for (String base : List.of("/api/me/schedule?", "/api/admin/classes/schedule?")) {
            String t = f.mgr().accessToken();
            call(HttpMethod.GET, base + "from=2026-01-01&to=2026-03-03", t, null).andExpect(status().isOk());
            call(HttpMethod.GET, base + "from=2026-01-01&to=2026-03-04", t, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.to").exists());
            call(HttpMethod.GET, base + "from=2026-01-05&to=2026-01-04", t, null).andExpect(status().isBadRequest());
            call(HttpMethod.GET, base + "from=2026-01-05&to=2026-01-05", t, null).andExpect(status().isOk());
            call(HttpMethod.GET, base + "from=abc", t, null).andExpect(status().isBadRequest());
            call(HttpMethod.GET, base + "to=" + today(70), t, null).andExpect(status().isBadRequest());
        }
        call(HttpMethod.GET, "/api/admin/classes/schedule?courseId=abc", f.mgr().accessToken(), null).andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/admin/classes/schedule?classId=1e9", f.mgr().accessToken(), null).andExpect(status().isBadRequest());
    }

    @Test
    void revokedOrExpiredStaffLoseScheduleAndSessions() throws Exception {
        var f = fx();
        long s = createGroup(f.teacherA(), f.a(), at(600), 60);
        var expired = withRole("TEACHER");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from, assigned_to) values (?, ?, 'ASSISTANT', ?, ?)", f.a(), expired.id(),
                LocalDate.now(ClassService.VN).minusDays(30), LocalDate.now(ClassService.VN).minusDays(1));
        var revoked = withRole("ASSISTANT");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from, revoked_at) values (?, ?, 'ASSISTANT', ?, CURRENT_TIMESTAMP)", f.a(),
                revoked.id(), LocalDate.now(ClassService.VN).minusDays(30));
        for (Account who : List.of(expired, revoked)) {
            assertFalse(ids(schedule(who)).contains(s));
            call(HttpMethod.GET, "/api/classes/" + f.a() + "/sessions", who.accessToken(), null).andExpect(status().isNotFound());
        }
        // học viên đã rút khỏi lớp không còn thấy lịch lớp, không xem được chuyên cần
        call(HttpMethod.DELETE, "/api/admin/classes/" + f.a() + "/members/" + f.studentA2().id(), f.mgr().accessToken(), null).andExpect(status().isOk());
        assertFalse(ids(schedule(f.studentA2())).contains(s));
        call(HttpMethod.GET, "/api/classes/" + f.a() + "/attendance/me", f.studentA2().accessToken(), null).andExpect(status().isNotFound());
        // lớp đóng: học viên thành COMPLETED, vẫn xem được chuyên cần của mình
        call(HttpMethod.POST, "/api/admin/classes/" + f.b() + "/close", f.mgr().accessToken(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/classes/" + f.b() + "/attendance/me", f.studentB().accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.ratePercent").value(nullValue()));
        // lịch giáo vụ chỉ gồm lớp OPEN
        call(HttpMethod.GET, "/api/admin/classes/schedule?classId=" + f.b(), f.mgr().accessToken(), null).andExpect(jsonPath("$", hasSize(0)));
        call(HttpMethod.GET, "/api/admin/classes/schedule?courseId=" + f.course(), f.mgr().accessToken(), null)
                .andExpect(jsonPath("$[*].id", hasItem((int) s))).andExpect(jsonPath("$[*].classId", everyItem(is((int) f.a()))));
    }

    @Test
    void patchOverlapChangedFlagsAndCancelledIgnored() throws Exception {
        var f = fx();
        Instant t1 = at(2000);
        Instant t2 = at(2200);
        long s1 = createGroup(f.teacherA(), f.a(), t1, 60);
        long s2 = createGroup(f.teacherA(), f.a(), t2, 60);
        String p2 = "/api/classes/" + f.a() + "/sessions/" + s2;
        String tok = f.teacherA().accessToken();
        call(HttpMethod.PATCH, p2, tok, Map.of("startsAt", t1.plus(30, ChronoUnit.MINUTES).toString(), "endsAt", t1.plus(90, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("session_overlap"))
                .andExpect(jsonPath("$.error.details.conflictSessionId").value(s1));
        // chỉ đổi giờ kết thúc cũng bị chặn
        call(HttpMethod.PATCH, "/api/classes/" + f.a() + "/sessions/" + s1, tok, Map.of("endsAt", t2.plus(1, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.conflictSessionId").value(s2));
        // chỉ đổi ghi chú, hoặc gửi lại y nguyên hình thức/link: không thành "đã đổi"
        call(HttpMethod.PATCH, p2, tok, Map.of("note", "Ôn tập")).andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(false)).andExpect(jsonPath("$.note").value("Ôn tập"));
        call(HttpMethod.PATCH, p2, tok, Map.of("mode", "ONLINE", "meetingUrl", URL, "startsAt", t2.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(false)).andExpect(jsonPath("$.previousStartsAt").value(nullValue()))
                .andExpect(jsonPath("$.note").value("Ôn tập"));
        // chạm ranh với s1 là được; giờ cũ lưu lại
        call(HttpMethod.PATCH, p2, tok, Map.of("startsAt", t1.plus(60, ChronoUnit.MINUTES).toString(), "endsAt", t1.plus(120, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.changed").value(true))
                .andExpect(jsonPath("$.previousStartsAt").value(t2.toString()))
                .andExpect(jsonPath("$.previousEndsAt").value(t2.plus(60, ChronoUnit.MINUTES).toString()));
        // rỗng xóa ghi chú
        call(HttpMethod.PATCH, p2, tok, Map.of("note", "")).andExpect(status().isOk()).andExpect(jsonPath("$.note").value(nullValue()));
        // s1 hủy thì không còn chặn
        call(HttpMethod.POST, "/api/classes/" + f.a() + "/sessions/" + s1 + "/cancel", tok, null).andExpect(status().isOk());
        call(HttpMethod.PATCH, p2, tok, Map.of("startsAt", t1.toString(), "endsAt", t1.plus(60, ChronoUnit.MINUTES).toString())).andExpect(status().isOk());
    }

    @Test
    void movingTutoringOntoStudentsGroupInAnotherCourseIsBlocked() throws Exception {
        var f = fx();
        long otherCourse = course();
        long c = newClass(otherCourse);
        var tC = withRole("TEACHER");
        staffOf(c, tC, "TEACHER");
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                c, otherCourse, f.studentA().id(), otherCourse + ":" + f.studentA().id());
        Instant g = at(3000);
        long groupC = createGroup(tC, c, g, 60);
        long tut = createTutoring(f.mgr(), f.a(), f.studentA().id(), f.assistantA().id(), at(3300), 60);
        call(HttpMethod.PATCH, "/api/classes/" + f.a() + "/sessions/" + tut, f.mgr().accessToken(),
                Map.of("startsAt", g.plus(30, ChronoUnit.MINUTES).toString(), "endsAt", g.plus(90, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.conflictSessionId").value(groupC));
        // trợ giảng tự sửa buổi kèm của mình cũng bị chặn như vậy
        call(HttpMethod.PATCH, "/api/classes/" + f.a() + "/sessions/" + tut, f.assistantA().accessToken(),
                Map.of("startsAt", g.toString(), "endsAt", g.plus(60, ChronoUnit.MINUTES).toString())).andExpect(status().isConflict());
        // buổi nhóm lớp khác bị hủy thì không còn chặn
        call(HttpMethod.POST, "/api/classes/" + c + "/sessions/" + groupC + "/cancel", tC.accessToken(), null).andExpect(status().isOk());
        call(HttpMethod.PATCH, "/api/classes/" + f.a() + "/sessions/" + tut, f.mgr().accessToken(),
                Map.of("startsAt", g.toString(), "endsAt", g.plus(60, ChronoUnit.MINUTES).toString())).andExpect(status().isOk());
    }

    @Test
    void attendanceNoteNullKeepsEmptyClearsAndEachChangeIsLogged() throws Exception {
        var f = fx();
        long s = createGroup(f.teacherA(), f.a(), at(-600), 60);
        long future = createGroup(f.teacherA(), f.a(), at(600), 60);
        String att = "/api/classes/" + f.a() + "/sessions/" + s + "/attendance";
        long u = f.studentA().id();
        mark(f.teacherA(), f.a(), s, List.of(Map.of("userId", u, "status", "PRESENT", "note", "  Có mặt sớm  ")));
        call(HttpMethod.GET, att, f.teacherA().accessToken(), null).andExpect(jsonPath("$[?(@.userId==" + u + ")].note").value(hasItem("Có mặt sớm")));
        mark(f.assistantA(), f.a(), s, List.of(Map.of("userId", u, "status", "PRESENT")));
        call(HttpMethod.GET, att, f.teacherA().accessToken(), null).andExpect(jsonPath("$[?(@.userId==" + u + ")].note").value(hasItem("Có mặt sớm")));
        call(HttpMethod.GET, att + "/history", f.teacherA().accessToken(), null).andExpect(jsonPath("$", hasSize(0)));
        mark(f.assistantA(), f.a(), s, List.of(Map.of("userId", u, "status", "PRESENT", "note", "")));
        mark(f.teacherA(), f.a(), s, List.of(Map.of("userId", u, "status", "LATE")));
        call(HttpMethod.GET, att + "/history", f.mgr().accessToken(), null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].oldNote").value("Có mặt sớm")).andExpect(jsonPath("$[0].newNote").value(nullValue()))
                .andExpect(jsonPath("$[0].changedBy").value(f.assistantA().id()))
                .andExpect(jsonPath("$[1].oldStatus").value("PRESENT")).andExpect(jsonPath("$[1].newStatus").value("LATE"))
                .andExpect(jsonPath("$[1].changedBy").value(f.teacherA().id()));
        call(HttpMethod.GET, att, f.teacherA().accessToken(), null).andExpect(jsonPath("$[?(@.userId==" + u + ")].markedBy").value(hasItem((int) f.teacherA().id())));
        // người ngoài buổi, buổi chưa diễn ra
        call(HttpMethod.PUT, att, f.teacherA().accessToken(), Map.of("marks", List.of(Map.of("userId", f.studentB().id(), "status", "ABSENT"))))
                .andExpect(status().isBadRequest());
        call(HttpMethod.PUT, "/api/classes/" + f.a() + "/sessions/" + future + "/attendance", f.teacherA().accessToken(),
                Map.of("marks", List.of(Map.of("userId", u, "status", "PRESENT")))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("session_not_started"));
        // buổi đã điểm danh khóa đổi giờ
        call(HttpMethod.PATCH, "/api/classes/" + f.a() + "/sessions/" + s, f.teacherA().accessToken(), Map.of("note", "x")).andExpect(status().isConflict());
    }

    @Test
    void waitingCursorHandlesTiesAndRejectsGarbage() throws Exception {
        var f = fx();
        long course = course();
        Instant same = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        List<Long> users = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            var s = register(newEmail(), PASSWORD);
            users.add(s.id());
            jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, created_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?)",
                    s.id(), course, java.sql.Timestamp.from(same));
        }
        // hết hạn thì không còn chờ
        var expired = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at, created_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?, ?)",
                expired.id(), course, java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)), java.sql.Timestamp.from(same.minus(1, ChronoUnit.DAYS)));
        List<Long> seen = new java.util.ArrayList<>();
        String cursor = "";
        for (int page = 0; page < 5; page++) {
            var res = body(call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + "&limit=1" + (cursor.isEmpty() ? "" : "&cursor=" + cursor),
                    f.mgr().accessToken(), null).andExpect(status().isOk()));
            res.get("data").forEach(n -> seen.add(n.get("userId").asLong()));
            if (res.get("nextCursor").isNull()) {
                break;
            }
            cursor = res.get("nextCursor").asText();
        }
        assertEquals(users, seen);
        call(HttpMethod.GET, "/api/me/classes/waiting", expired.accessToken(), null).andExpect(jsonPath("$", hasSize(0)));
        for (String bad : List.of("abc", "Zm9vOmJhcg", "OTk5", "-")) {
            call(HttpMethod.GET, "/api/admin/classes/waiting?cursor=" + bad, f.mgr().accessToken(), null).andExpect(status().isBadRequest());
        }
        call(HttpMethod.GET, "/api/admin/classes/waiting?limit=100000", f.mgr().accessToken(), null).andExpect(status().is(org.hamcrest.Matchers.oneOf(200, 400)));
        assertTrue(containsInAnyOrder(users.toArray()).matches(seen));
    }
}
