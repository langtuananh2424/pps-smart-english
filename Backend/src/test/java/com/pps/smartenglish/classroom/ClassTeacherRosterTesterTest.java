package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester #196 (FR-CLS-09, D-245): phân quyền, trường trả về, đầu vào xấu, LIKE thoát ký tự, phân trang khi hòa tải, biên tuần
 * giờ VN và cửa sổ 28 ngày bằng đồng hồ giả, buổi của người khác, lớp đã đóng.
 * Cùng cấu hình context với ClassBulkTesterTest để dùng lại context.
 */
@Import(MutableClockConfig.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.pps.smartenglish.classroom.D180ScheduleQueryCountTesterTest$ThreadSqlCounter")
class ClassTeacherRosterTesterTest extends ClassTestBase {

    private static final String URL = "/api/admin/classes/teachers";

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private static String tag() {
        return "Qt" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static String enc(String s) {
        return s; // MockMvc tự mã hóa URL (kể cả %), mã hóa trước sẽ thành hai lần
    }

    private Account person(String role, String displayName) throws Exception {
        var a = withRole(role);
        name(a, displayName);
        return a;
    }

    private JsonNode roster(Account mgr, String query) throws Exception {
        return body(call(HttpMethod.GET, URL + "?" + query, mgr.accessToken(), null).andExpect(status().isOk()));
    }

    private int code(Account mgr, String query) throws Exception {
        return call(HttpMethod.GET, URL + "?" + query, mgr.accessToken(), null).andReturn().getResponse().getStatus();
    }

    private JsonNode only(Account mgr, String t) throws Exception {
        var rows = roster(mgr, "q=" + enc(t)).get("data");
        assertEquals(1, rows.size(), rows.toString());
        return rows.get(0);
    }

    private void session(long classId, long teacherId, Instant start, int minutes, String kind, String status) {
        Long student = "TUTORING".equals(kind) ? teacherId : null;
        jdbc.update("insert into class_sessions (class_id, kind, student_id, mode, starts_at, ends_at, taught_by, status, created_by) values (?, ?, ?, 'ONLINE', ?, ?, ?, ?, ?)",
                classId, kind, student, Timestamp.from(start), Timestamp.from(start.plus(minutes, ChronoUnit.MINUTES)), teacherId, status, teacherId);
    }

    /** Thứ hai 00:00 giờ VN của tuần sau (theo giờ thật), trong vòng 7 ngày tới để token/ngày lớp vẫn hợp lệ. */
    private static Instant nextMondayVn() {
        return LocalDate.now(ClassService.VN).with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay(ClassService.VN).toInstant();
    }

    // ---------- Phân quyền ----------

    @Test
    void anonymousIs401AndTeacherAssistantStudentAre403AdminIs200() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get(URL)).andExpect(status().isUnauthorized());
        send(MockMvcRequestBuilders.get(URL), "not-a-jwt").andExpect(status().isUnauthorized());
        var teacher = withRole("TEACHER");
        var assistant = withRole("ASSISTANT");
        var student = register(newEmail(), PASSWORD);
        long cls = newClass(course());
        staffOf(cls, teacher, "TEACHER");
        staffOf(cls, assistant, "ASSISTANT");
        for (var who : List.of(teacher, assistant, student)) {
            call(HttpMethod.GET, URL, who.accessToken(), null).andExpect(status().isForbidden());
            call(HttpMethod.GET, URL + "?role=TEACHER&page=1", who.accessToken(), null).andExpect(status().isForbidden());
        }
        call(HttpMethod.GET, URL, withRole("ADMIN").accessToken(), null).andExpect(status().isOk());
    }

    @Test
    void writeMethodsAreNotExposed() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        for (var m : List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE, HttpMethod.PATCH)) {
            int code = call(m, URL, mgr.accessToken(), java.util.Map.of()).andReturn().getResponse().getStatus();
            assertTrue(code == 405 || code == 404, m + " -> " + code);
        }
    }

    // ---------- Lộ dữ liệu ----------

    @Test
    void rowExposesOnlyDocumentedFieldsNoEmail() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " A");
        long cls = newClass(course());
        staffOf(cls, p, "TEACHER");
        session(cls, p.id(), Instant.now().plus(1, ChronoUnit.DAYS), 60, "GROUP", "SCHEDULED");
        var res = roster(mgr, "q=" + t);
        assertEquals(Set.of("data", "total", "nextCursor"), fields(res));
        var row = res.get("data").get(0);
        assertEquals(Set.of("userId", "displayName", "username", "roles", "classes", "sessionsThisWeek", "weeklySlots"), fields(row));
        assertEquals(Set.of("classId", "name", "role"), fields(row.get("classes").get(0)));
        assertFalse(res.toString().contains(p.email()), "lộ email");
        assertFalse(res.toString().toLowerCase().contains("password"));
    }

    private static Set<String> fields(JsonNode n) {
        Set<String> s = new HashSet<>();
        for (Iterator<String> it = n.fieldNames(); it.hasNext();) {
            s.add(it.next());
        }
        return s;
    }

    // ---------- Đầu vào xấu ----------

    @Test
    void badPagingAndRoleAre400NotServerErrors() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        for (String q : List.of("limit=0", "limit=-1", "limit=abc", "limit=1.5", "limit=99999999999", "page=0", "page=-1", "page=abc",
                "page=10001", "page=99999999999999", "role=STUDENT", "role=ADMIN", "role=TEACHER,ASSISTANT", "role=" + enc("' OR 1=1--"))) {
            assertEquals(400, code(mgr, q), q);
        }
    }

    @Test
    void largeLimitIsClampedAndDeepPageIsEmptyButTotalKept() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var res = roster(mgr, "limit=1000");
        assertTrue(res.get("data").size() <= 100, "limit không bị chặn: " + res.get("data").size());
        var deep = roster(mgr, "page=10000&limit=100");
        assertEquals(0, deep.get("data").size());
        assertTrue(deep.get("total").asLong() >= 0);
        // role chữ thường / có khoảng trắng vẫn nhận; rỗng = cả hai vai
        assertEquals(200, code(mgr, "role=teacher"));
        assertEquals(200, code(mgr, "role=" + enc(" ASSISTANT ")));
        assertEquals(200, code(mgr, "role="));
    }

    @Test
    void searchTreatsLikeWildcardsAndQuotesLiterally() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        person("TEACHER", t + " 50% off");
        person("TEACHER", t + " 50x off");
        person("TEACHER", t + " a!b");
        person("TEACHER", t + " c\\d");
        person("TEACHER", t + " O'Neil");
        assertEquals(1, roster(mgr, "q=" + enc(t + " 50%")).get("data").size());
        assertEquals(0, roster(mgr, "q=" + enc(t + " 5_% off")).get("data").size());
        assertEquals(1, roster(mgr, "q=" + enc(t + " a!b")).get("data").size());
        assertEquals(1, roster(mgr, "q=" + enc(t + " c\\d")).get("data").size());
        assertEquals(1, roster(mgr, "q=" + enc(t + " o'neil")).get("data").size());
        assertEquals(0, roster(mgr, "q=" + enc(t + "' OR '1'='1")).get("data").size());
        assertEquals(0, roster(mgr, "q=" + enc(t + "'); DROP TABLE users;--")).get("data").size());
        assertEquals(5, roster(mgr, "q=" + t).get("total").asInt());
    }

    @Test
    void veryLongQueryReturnsEmptyNotError() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var res = roster(mgr, "q=" + "x".repeat(5000));
        assertEquals(0, res.get("data").size());
        assertEquals(0, res.get("total").asInt());
    }

    @Test
    void searchMatchesVietnameseNamesAndUsernameCaseInsensitively() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var viet = person("TEACHER", t + " Đỗ Thị Hoa");
        var other = withRole("ASSISTANT");
        String username = jdbc.queryForObject("select username from users where id = ?", String.class, other.id());
        assertEquals(viet.id(), only(mgr, t + " đỗ thị").get("userId").asLong());
        var row = only(mgr, username.toUpperCase());
        assertEquals(other.id(), row.get("userId").asLong());
        assertEquals(username, row.get("username").asText());
    }

    // ---------- Ai có mặt ----------

    @Test
    void userWithBothRolesAppearsOnceUnderEveryFilterAndTotalCountsOnce() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var both = person("TEACHER", t + " Both");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ASSISTANT'", both.id());
        long cls = newClass(course());
        long cls2 = newClass(course());
        staffOf(cls, both, "TEACHER");
        staffOf(cls2, both, "ASSISTANT");
        for (String f : List.of("", "&role=TEACHER", "&role=ASSISTANT")) {
            var res = roster(mgr, "q=" + t + f);
            assertEquals(1, res.get("data").size(), f);
            assertEquals(1, res.get("total").asInt(), f);
            assertEquals(2, res.get("data").get(0).get("roles").size());
            assertEquals(2, res.get("data").get(0).get("classes").size());
        }
    }

    @Test
    void userWhoLostTeachingRoleIsExcludedEvenWithLiveAssignment() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " Ex");
        staffOf(newClass(course()), p, "TEACHER");
        jdbc.update("delete from user_roles where user_id = ? and role_id = (select id from roles where code = 'TEACHER')", p.id());
        assertEquals(0, roster(mgr, "q=" + t).get("data").size());
    }

    @Test
    void assignmentEndingTodayStillCountsStartingTodayCounts() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("ASSISTANT", t + " Edge");
        long ends = newClass(course());
        long starts = newClass(course());
        staffOf(ends, p, "ASSISTANT");
        staffOf(starts, p, "ASSISTANT");
        LocalDate today = LocalDate.now(ClassService.VN);
        jdbc.update("update class_staff set assigned_to = ? where class_id = ?", today, ends);
        jdbc.update("update class_staff set assigned_from = ? where class_id = ?", today, starts);
        assertEquals(2, only(mgr, t).get("classes").size());
    }

    // ---------- Đếm buổi ----------

    @Test
    void sessionsTaughtByAnotherPersonAreNotCounted() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var a = person("TEACHER", t + " A");
        var b = person("ASSISTANT", t + " B");
        long cls = newClass(course());
        staffOf(cls, a, "TEACHER");
        staffOf(cls, b, "ASSISTANT");
        Instant soon = Instant.now().plus(10, ChronoUnit.MINUTES);
        // buổi của lớp a làm giáo viên chính nhưng b dạy (kèm 1-1): chỉ tính cho b
        session(cls, b.id(), soon, 30, "TUTORING", "SCHEDULED");
        session(cls, b.id(), soon.plus(1, ChronoUnit.DAYS), 30, "GROUP", "SCHEDULED");
        var rows = roster(mgr, "q=" + t).get("data");
        assertEquals(2, rows.size());
        for (var r : rows) {
            if (r.get("userId").asLong() == a.id()) {
                assertEquals(0, r.get("sessionsThisWeek").asInt(), r.toString());
                assertEquals(0, r.get("weeklySlots").size(), r.toString());
            } else {
                assertEquals(sessionsInWeekOf(soon), r.get("sessionsThisWeek").asInt(), r.toString());
                assertEquals(2, r.get("weeklySlots").size(), r.toString());
            }
        }
    }

    /** Số buổi của b (đã tạo ở trên) rơi vào tuần VN hiện tại: soon luôn trong tuần, soon+1 ngày có thể sang tuần sau. */
    private static int sessionsInWeekOf(Instant soon) {
        Instant weekEnd = LocalDate.now(ClassService.VN).with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay(ClassService.VN).toInstant();
        return soon.plus(1, ChronoUnit.DAYS).isBefore(weekEnd) ? 2 : 1;
    }

    /**
     * Chọn một người mở Lịch học lọc theo người đó (FR-CLS-09); Lịch học chỉ hiện lớp OPEN (ScheduleService.all). Buổi còn SCHEDULED
     * của lớp đã đóng không được tính, nếu không số "Buổi tuần này" và khung giờ lệch với lịch mở ra.
     */
    @Test
    void sessionsOfClosedClassesAreNotCountedSoRosterMatchesSchedule() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        var p = person("TEACHER", t + " Closed");
        long cls = newClass(course());
        staffOf(cls, p, "TEACHER");
        session(cls, p.id(), Instant.now().plus(5, ChronoUnit.MINUTES), 30, "GROUP", "SCHEDULED");
        jdbc.update("update classes set status = 'CLOSED' where id = ?", cls);
        var row = only(mgr, t);
        assertEquals(0, row.get("classes").size());
        assertEquals(0, row.get("sessionsThisWeek").asInt(), "buổi của lớp đã đóng vẫn được tính");
        assertEquals(0, row.get("weeklySlots").size(), "khung giờ vẫn lấy từ lớp đã đóng");
    }

    // ---------- Biên tuần VN (đồng hồ giả) ----------

    @Test
    void weekBoundaryFollowsVietnamTimeWithFixedClock() throws Exception {
        String t = tag();
        var p = person("TEACHER", t + " W");
        long cls = newClass(course());
        Instant b = nextMondayVn();
        session(cls, p.id(), b.minus(1, ChronoUnit.MINUTES), 1, "GROUP", "SCHEDULED");             // CN 23:59 tuần W
        session(cls, p.id(), b, 30, "TUTORING", "SCHEDULED");                                      // T2 00:00 tuần W+1
        session(cls, p.id(), b.plus(7, ChronoUnit.DAYS).minus(1, ChronoUnit.MINUTES), 1, "GROUP", "SCHEDULED"); // CN 23:59 W+1
        session(cls, p.id(), b.plus(7, ChronoUnit.DAYS), 30, "GROUP", "SCHEDULED");                // T2 tuần W+2

        clock.set(b.minusSeconds(1));
        var mgr = withRole("TRAINING_MANAGER");
        assertEquals(1, only(mgr, t).get("sessionsThisWeek").asInt(), "CN 23:59:59 VN vẫn là tuần cũ");

        clock.set(b);
        mgr = withRole("TRAINING_MANAGER");
        assertEquals(2, only(mgr, t).get("sessionsThisWeek").asInt(), "T2 00:00 VN sang tuần mới");

        // 00:30 VN thứ hai = 17:30 UTC chủ nhật: tính theo UTC sẽ ra tuần cũ
        clock.set(b.plus(30, ChronoUnit.MINUTES));
        mgr = withRole("TRAINING_MANAGER");
        assertEquals(2, only(mgr, t).get("sessionsThisWeek").asInt(), "phải theo giờ VN, không theo UTC");
    }

    @Test
    void weeklySlotsWindowIsNowInclusiveToNowPlus28DaysExclusive() throws Exception {
        String t = tag();
        var p = person("TEACHER", t + " S");
        long cls = newClass(course());
        Instant now = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MINUTES);
        session(cls, p.id(), now, 30, "GROUP", "SCHEDULED");                                         // đúng now: có
        session(cls, p.id(), now.minus(1, ChronoUnit.MINUTES), 55, "GROUP", "SCHEDULED");            // trước now: không
        session(cls, p.id(), now.plus(28, ChronoUnit.DAYS).minus(1, ChronoUnit.MINUTES), 50, "GROUP", "SCHEDULED"); // còn trong cửa sổ
        session(cls, p.id(), now.plus(28, ChronoUnit.DAYS), 45, "GROUP", "SCHEDULED");               // đúng +28 ngày: không
        clock.set(now);
        var mgr = withRole("TRAINING_MANAGER");
        var slots = only(mgr, t).get("weeklySlots");
        List<String> got = new ArrayList<>();
        slots.forEach(s -> got.add(s.get("dayOfWeek").asInt() + " " + s.get("start").asText() + "-" + s.get("end").asText()));
        ZonedDateTime a = now.atZone(ClassService.VN);
        ZonedDateTime c = now.plus(28, ChronoUnit.DAYS).minus(1, ChronoUnit.MINUTES).atZone(ClassService.VN);
        assertEquals(2, got.size(), got.toString());
        assertTrue(got.contains(a.getDayOfWeek().getValue() + " " + hm(a) + "-" + hm(a.plusMinutes(30))), got.toString());
        assertTrue(got.contains(c.getDayOfWeek().getValue() + " " + hm(c) + "-" + hm(c.plusMinutes(50))), got.toString());
    }

    private static String hm(ZonedDateTime z) {
        return String.format("%02d:%02d", z.getHour(), z.getMinute());
    }

    // ---------- Phân trang khi hòa ----------

    @Test
    void tiedLoadAndIdenticalNamesPageDeterministicallyWithoutDuplicatesOrGaps() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String t = tag();
        List<Long> created = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            created.add(person(i % 2 == 0 ? "TEACHER" : "ASSISTANT", t + " Same").id());
        }
        List<Long> seen = new ArrayList<>();
        for (int page = 1; page <= 3; page++) {
            var res = roster(mgr, "q=" + t + "&page=" + page + "&limit=2");
            assertEquals(5, res.get("total").asInt());
            res.get("data").forEach(r -> seen.add(r.get("userId").asLong()));
        }
        assertEquals(created.stream().sorted().toList(), seen, "trùng hoặc sót giữa các trang");
        // gọi lại trang 2 cho cùng kết quả
        var again = roster(mgr, "q=" + t + "&page=2&limit=2").get("data");
        assertEquals(seen.get(2), again.get(0).get("userId").asLong());
        assertEquals(seen.get(3), again.get(1).get("userId").asLong());
    }
}
