package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.classroom.service.ClassService;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.DayOfWeek;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

/** FR-CLS-09 (D-245): danh sách người dạy cho giáo vụ. Mỗi test dùng một thẻ riêng trong tên để cô lập với dữ liệu test khác. */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.pps.smartenglish.classroom.ClassTeacherRosterTest$SqlCounter")
class ClassTeacherRosterTest extends ClassTestBase {

    public static class SqlCounter implements StatementInspector {
        static final ThreadLocal<long[]> COUNT = ThreadLocal.withInitial(() -> new long[1]);

        @Override
        public String inspect(String sql) {
            COUNT.get()[0]++;
            return sql;
        }
    }

    private static String tag() {
        return "Qx" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private Account person(String role, String displayName) throws Exception {
        var a = withRole(role);
        name(a, displayName);
        return a;
    }

    private JsonNode roster(Account mgr, String query) throws Exception {
        return body(call(HttpMethod.GET, "/api/admin/classes/teachers?" + query, mgr.accessToken(), null).andExpect(status().isOk()));
    }

    private void session(long classId, long teacherId, Instant start, int minutes, String kind, String status) {
        Long student = "TUTORING".equals(kind) ? teacherId : null;
        jdbc.update("insert into class_sessions (class_id, kind, student_id, mode, starts_at, ends_at, taught_by, status, created_by) values (?, ?, ?, 'ONLINE', ?, ?, ?, ?, ?)",
                classId, kind, student, Timestamp.from(start), Timestamp.from(start.plus(minutes, ChronoUnit.MINUTES)), teacherId, status, teacherId);
    }

    private static Instant mondayStart() {
        return LocalDate.now(ClassService.VN).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(ClassService.VN).toInstant();
    }

    @Test
    void rosterHasTeachersAndAssistantsOnlyAndActiveOnly() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var teacher = person("TEACHER", t + " Giáo viên");
        var assistant = person("ASSISTANT", t + " Trợ giảng");
        var locked = person("TEACHER", t + " Bị khóa");
        var deleted = person("ASSISTANT", t + " Đã xóa");
        person("TRAINING_MANAGER", t + " Giáo vụ");
        jdbc.update("update users set status = 'LOCKED' where id = ?", locked.id());
        jdbc.update("update users set status = 'DELETED' where id = ?", deleted.id());
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ASSISTANT'", teacher.id());

        var rows = roster(mgr, "q=" + t).get("data");
        assertEquals(2, rows.size());
        JsonNode both = null;
        JsonNode only = null;
        for (var r : rows) {
            if (r.get("userId").asLong() == teacher.id()) {
                both = r;
            } else {
                only = r;
            }
        }
        assertEquals(t + " Giáo viên", both.get("displayName").asText());
        assertEquals(2, both.get("roles").size());
        assertEquals(assistant.id(), only.get("userId").asLong());
        assertEquals("ASSISTANT", only.get("roles").get(0).asText());
        assertEquals(0, only.get("sessionsThisWeek").asInt());
        assertEquals(0, only.get("classes").size());
        assertEquals(0, only.get("weeklySlots").size());
    }

    @Test
    void classesAreLiveAssignmentsOnOpenClassesWithTheirRole() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " A");
        long course = course();
        long main = newClass(course);
        long assist = newClass(course);
        long closed = newClass(course);
        long revoked = newClass(course);
        long expired = newClass(course);
        long future = newClass(course);
        staffOf(main, p, "TEACHER");
        staffOf(assist, p, "ASSISTANT");
        staffOf(closed, p, "TEACHER");
        staffOf(revoked, p, "TEACHER");
        staffOf(expired, p, "TEACHER");
        staffOf(future, p, "TEACHER");
        jdbc.update("update classes set status = 'CLOSED' where id = ?", closed);
        jdbc.update("update class_staff set revoked_at = CURRENT_TIMESTAMP where class_id = ?", revoked);
        jdbc.update("update class_staff set assigned_to = ? where class_id = ?", LocalDate.now(ClassService.VN).minusDays(1), expired);
        jdbc.update("update class_staff set assigned_from = ? where class_id = ?", LocalDate.now(ClassService.VN).plusDays(1), future);

        var classes = roster(mgr, "q=" + t).get("data").get(0).get("classes");
        assertEquals(2, classes.size());
        for (var c : classes) {
            long id = c.get("classId").asLong();
            assertTrue(id == main || id == assist);
            assertEquals(id == main ? "TEACHER" : "ASSISTANT", c.get("role").asText());
        }
    }

    @Test
    void sessionsThisWeekUseVietnamWeekAndSkipCancelled() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " A");
        long cls = newClass(course());
        Instant monday = mondayStart();
        Instant nextMonday = monday.plus(7, ChronoUnit.DAYS);
        session(cls, p.id(), monday, 60, "GROUP", "SCHEDULED");                                   // thứ hai 00:00: tính
        session(cls, p.id(), nextMonday.minus(30, ChronoUnit.MINUTES), 20, "TUTORING", "SCHEDULED"); // chủ nhật 23:30: tính
        session(cls, p.id(), nextMonday, 60, "GROUP", "SCHEDULED");                               // thứ hai tuần sau 00:00: không
        session(cls, p.id(), monday.minus(1, ChronoUnit.MINUTES), 60, "GROUP", "SCHEDULED");      // chủ nhật 23:59 tuần trước: không
        session(cls, p.id(), monday.plus(1, ChronoUnit.DAYS), 60, "GROUP", "CANCELLED");          // đã hủy: không
        assertEquals(2, roster(mgr, "q=" + t).get("data").get(0).get("sessionsThisWeek").asInt());
    }

    @Test
    void weeklySlotsCoverNext28DaysAsDistinctSortedVietnamTimes() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " A");
        long cls = newClass(course());
        Instant d1 = LocalDate.now(ClassService.VN).plusDays(2).atTime(19, 0).atZone(ClassService.VN).toInstant();
        session(cls, p.id(), d1, 90, "GROUP", "SCHEDULED");
        session(cls, p.id(), d1.plus(7, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED");       // cùng khung: gộp
        session(cls, p.id(), d1.plus(1, ChronoUnit.DAYS).minus(60, ChronoUnit.MINUTES), 45, "TUTORING", "SCHEDULED");
        session(cls, p.id(), d1.plus(3, ChronoUnit.DAYS), 90, "GROUP", "CANCELLED");       // hủy: không
        session(cls, p.id(), d1.plus(40, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED");      // quá 28 ngày
        session(cls, p.id(), Instant.now().minus(2, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED"); // đã qua
        var slots = roster(mgr, "q=" + t).get("data").get(0).get("weeklySlots");
        assertEquals(2, slots.size());
        ZonedDateTime z = d1.atZone(ClassService.VN);
        ZonedDateTime tut = d1.plus(1, ChronoUnit.DAYS).minus(60, ChronoUnit.MINUTES).atZone(ClassService.VN);
        boolean sorted = slots.get(0).get("dayOfWeek").asInt() <= slots.get(1).get("dayOfWeek").asInt();
        assertTrue(sorted);
        var group = slots.get(0).get("dayOfWeek").asInt() == z.getDayOfWeek().getValue() ? slots.get(0) : slots.get(1);
        assertEquals("19:00", group.get("start").asText());
        assertEquals("20:30", group.get("end").asText());
        assertEquals(z.getDayOfWeek().getValue(), group.get("dayOfWeek").asInt());
        assertTrue(slots.toString().contains("\"dayOfWeek\":" + tut.getDayOfWeek().getValue()));
    }

    @Test
    void sortedByWeekLoadThenNameAndPagesDoNotOverlap() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var c = person("TEACHER", t + " C");
        var a = person("TEACHER", t + " A");
        var b = person("TEACHER", t + " B");
        var d = person("ASSISTANT", t + " D");
        long cls = newClass(course());
        session(cls, a.id(), mondayStart().plus(1, ChronoUnit.HOURS), 30, "GROUP", "SCHEDULED");
        session(cls, a.id(), mondayStart().plus(3, ChronoUnit.HOURS), 30, "GROUP", "SCHEDULED");
        session(cls, d.id(), mondayStart().plus(1, ChronoUnit.HOURS), 30, "GROUP", "SCHEDULED");
        // tải: B=0, C=0, D=1, A=2 -> B, C, D, A
        var all = roster(mgr, "q=" + t + "&page=1&limit=10");
        assertEquals(4, all.get("total").asInt());
        long[] expected = {b.id(), c.id(), d.id(), a.id()};
        for (int i = 0; i < 4; i++) {
            assertEquals(expected[i], all.get("data").get(i).get("userId").asLong());
        }
        var p1 = roster(mgr, "q=" + t + "&page=1&limit=3").get("data");
        var p2 = roster(mgr, "q=" + t + "&page=2&limit=3").get("data");
        assertEquals(3, p1.size());
        assertEquals(1, p2.size());
        assertEquals(a.id(), p2.get(0).get("userId").asLong());
    }

    @Test
    void searchIsCaseInsensitiveEscapedAndRoleFilterWorks() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        person("TEACHER", t + " Co Lan");
        person("ASSISTANT", t + " Tro_1");
        person("ASSISTANT", t + " TroX1");
        assertEquals(1, roster(mgr, "q=" + t.toLowerCase() + " co LAN").get("data").size());
        assertEquals(1, roster(mgr, "q=" + t + " Tro_1").get("data").size());
        assertEquals(1, roster(mgr, "q=" + t + "&role=TEACHER").get("data").size());
        assertEquals(2, roster(mgr, "q=" + t + "&role=ASSISTANT").get("data").size());
        call(HttpMethod.GET, "/api/admin/classes/teachers?role=STUDENT", mgr.accessToken(), null).andExpect(status().isBadRequest());
    }

    @Test
    void requiresClassManage() throws Exception {
        var teacher = withRole("TEACHER");
        call(HttpMethod.GET, "/api/admin/classes/teachers", teacher.accessToken(), null).andExpect(status().isForbidden());
        var mgr = withRole("TRAINING_MANAGER");
        call(HttpMethod.GET, "/api/admin/classes/teachers", mgr.accessToken(), null).andExpect(status().isOk()).andExpect(jsonPath("$.data").exists());
    }

    @Test
    void queryCountDoesNotGrowWithPageSize() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long cls = newClass(course());
        String t = tag();
        long small = measure(mgr, t + "s", cls, 2);
        long big = measure(mgr, t + "b", cls, 15);
        assertTrue(big <= small + 1, "N+1: " + small + " -> " + big);
    }

    private long measure(Account mgr, String t, long cls, int people) throws Exception {
        for (int i = 0; i < people; i++) {
            var p = person("TEACHER", t + " " + i);
            staffOf(cls, p, "TEACHER");
            session(cls, p.id(), Instant.now().plus(1 + i, ChronoUnit.DAYS), 60, "GROUP", "SCHEDULED");
        }
        call(HttpMethod.GET, "/api/admin/classes/teachers?q=" + t, mgr.accessToken(), null).andExpect(status().isOk());
        SqlCounter.COUNT.get()[0] = 0;
        var rows = body(call(HttpMethod.GET, "/api/admin/classes/teachers?q=" + t + "&limit=100", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(people)))).get("data");
        assertEquals(people, rows.size());
        return SqlCounter.COUNT.get()[0];
    }
}
