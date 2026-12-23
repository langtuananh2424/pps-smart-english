package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester #192 (FR-CLS-03, D-243, D-244): phân quyền, đầu vào xấu, biên, rollback giữa lô, đua nhau (P0), lịch tuần theo
 * giờ VN và không N+1.
 */
@Import(MutableClockConfig.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.pps.smartenglish.classroom.D180ScheduleQueryCountTesterTest$ThreadSqlCounter")
class ClassBulkTesterTest extends ClassTestBase {

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private void enroll(Account s, long courseId, Object expiresAt) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?)",
                s.id(), courseId, expiresAt);
    }

    private Account student(long courseId) throws Exception {
        var s = register(newEmail(), PASSWORD);
        enroll(s, courseId, null);
        return s;
    }

    private long classOf(long courseId, int capacity) {
        long id = newClass(courseId);
        jdbc.update("update classes set capacity = ? where id = ?", capacity, id);
        return id;
    }

    private ResultActions bulk(Account who, long classId, Object ids) throws Exception {
        return call(HttpMethod.POST, "/api/admin/classes/" + classId + "/members/bulk", who.accessToken(), Map.of("userIds", ids));
    }

    private ResultActions bulkRaw(Account who, long classId, String body) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/admin/classes/" + classId + "/members/bulk").contentType(MediaType.APPLICATION_JSON).content(body),
                who.accessToken());
    }

    private long active(long classId) {
        return count("select count(*) from class_members where class_id = ? and status = 'ACTIVE'", classId);
    }

    private List<Long> ids(List<Account> list) {
        return list.stream().map(Account::id).toList();
    }

    // ---------- Phân quyền ----------

    @Test
    void teacherAssistantStudentAndAnonymousCannotBulkAssign() throws Exception {
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, assistant, "ASSISTANT");
        for (var who : List.of(teacher, assistant, s)) {
            bulk(who, cls, List.of(s.id())).andExpect(status().isForbidden());
        }
        send(MockMvcRequestBuilders.post("/api/admin/classes/" + cls + "/members/bulk").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userIds\":[" + s.id() + "]}"), null).andExpect(status().isUnauthorized());
        assertEquals(0, active(cls));
    }

    @Test
    void adminRoleCanBulkAssign() throws Exception {
        var admin = withRole("ADMIN");
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        bulk(admin, cls, List.of(s.id())).andExpect(status().isCreated());
        assertEquals(1, active(cls));
    }

    // ---------- Đầu vào xấu ----------

    @Test
    void malformedBodiesAre400NotServerErrors() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        for (String body : List.of("{}", "{\"userIds\":null}", "{\"userIds\":\"abc\"}", "{\"userIds\":[1,\"x\"]}", "{\"userIds\":[null]}",
                "{\"userIds\":[" + s.id() + ",null]}", "{\"userIds\":{\"a\":1}}", "not json", "{\"userIds\":[99999999999999999999999]}")) {
            int code = bulkRaw(mgr, cls, body).andReturn().getResponse().getStatus();
            assertEquals(400, code, "body " + body);
        }
        assertEquals(0, active(cls));
    }

    @Test
    void negativeAndZeroIdsAreRejectedPerPersonWithoutWriting() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        bulk(mgr, cls, List.of(s.id(), -5L, 0L)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("bulk_rejected"))
                .andExpect(jsonPath("$.error.details.rejected.length()").value(2))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_student"));
        assertEquals(0, active(cls));
    }

    @Test
    void hugeArrayIsRejectedByValidationQuickly() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long cls = classOf(course(), 10);
        StringBuilder sb = new StringBuilder("{\"userIds\":[");
        for (int i = 1; i <= 200_000; i++) {
            sb.append(i).append(i < 200_000 ? "," : "");
        }
        sb.append("]}");
        D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0] = 0;
        bulkRaw(mgr, cls, "{\"userIds\":[]}").andExpect(status().isBadRequest());
        long baseline = D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0]; // câu của tầng xác thực/phân quyền
        D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0] = 0;
        long t0 = System.nanoTime();
        bulkRaw(mgr, cls, sb.toString()).andExpect(status().isBadRequest());
        long ms = (System.nanoTime() - t0) / 1_000_000;
        long sql = D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0];
        System.out.printf("[tester] bulk 200k ids -> %d ms, %d SQL (baseline %d)%n", ms, sql, baseline);
        assertTrue(ms < 3000, "200k id mất " + ms + " ms");
        assertEquals(baseline, sql, "không được truy vấn dữ liệu khi mảng vượt giới hạn");
    }

    @Test
    void unknownOrNonNumericClassIdIs404() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var s = student(course());
        bulk(mgr, 999_999_999L, List.of(s.id())).andExpect(status().isNotFound());
        call(HttpMethod.POST, "/api/admin/classes/abc/members/bulk", mgr.accessToken(), Map.of("userIds", List.of(s.id())))
                .andExpect(status().isNotFound());
    }

    // ---------- Lộ dữ liệu ----------

    /**
     * Xếp lẻ trả 404/409 không kèm tên; bulk trả tên hiển thị của bất kỳ tài khoản nào theo id (kể cả quản trị/nhân sự),
     * cho phép dò tên theo id 50 người một lần. Tài khoản không có quyền học khóa thì không nên trả tên.
     */
    @Test
    void rejectedListDoesNotDiscloseNamesOfUnrelatedAccounts() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var admin = withRole("ADMIN");
        name(admin, "Quản trị Bí Mật");
        var body = body(bulk(mgr, cls, List.of(admin.id())).andExpect(status().isConflict()));
        JsonNode r = body.get("error").get("details").get("rejected").get(0);
        assertEquals("not_eligible", r.get("reason").asText());
        assertTrue(r.get("name").isNull(), "rejected lộ tên tài khoản không liên quan: " + r.get("name"));
        assertTrue(!body.toString().contains(admin.email()), "lộ email");
    }

    // ---------- Biên ----------

    @Test
    void exactlyFiftyInOneGoIsAccepted() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 50);
        List<Account> list = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            list.add(student(course));
        }
        bulk(mgr, cls, ids(list)).andExpect(status().isCreated()).andExpect(jsonPath("$.assigned").value(50));
        assertEquals(50, active(cls));
        assertEquals(50, count("select count(*) from audit_logs where action = 'CLASS_MEMBER_ASSIGN' and target_id = ?", String.valueOf(cls)));
    }

    @Test
    void classWithExactlyEnoughSeatsAcceptsAndOneMoreRejects() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 3);
        memberOf(cls, course);
        var a = student(course);
        var b = student(course);
        var c = student(course);
        bulk(mgr, cls, List.of(a.id(), b.id(), c.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.seatsLeft").value(2));
        bulk(mgr, cls, List.of(a.id(), b.id())).andExpect(status().isCreated());
        assertEquals(3, active(cls));
    }

    @Test
    void enrollmentOfAnotherCourseDoesNotQualify() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long other = course();
        long cls = classOf(course, 10);
        var s = student(other);
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_eligible"));
        assertEquals(0, active(cls));
    }

    @Test
    void enrollmentExpiringExactlyNowIsRejectedOneSecondBeforeIsAccepted() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        Instant t = Instant.now().plusSeconds(30).truncatedTo(ChronoUnit.SECONDS);
        var s = register(newEmail(), PASSWORD);
        enroll(s, course, Timestamp.from(t));
        clock.set(t);
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_eligible"));
        clock.set(t.minusSeconds(1));
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isCreated());
    }

    @Test
    void enrollmentWithStatusExpiredIsRejected() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        jdbc.update("update user_course_enrollments set status = 'EXPIRED' where user_id = ?", s.id());
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_eligible"));
    }

    /** D-243 (3) "không còn chờ": tài khoản đã xóa không ở danh sách chờ (ClassMemberRepository.WAITING) thì không được xếp. */
    @Test
    void deletedAccountIsNotWaitingSoBulkRejects() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var s = student(course);
        jdbc.update("update users set status = 'DELETED' where id = ?", s.id());
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("bulk_rejected"))
                .andExpect(jsonPath("$.error.details.rejected[0].userId").value(s.id()))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_waiting"));
        assertEquals(0, active(cls));
    }

    /** D-243 (3): học viên đã học xong (COMPLETED) một lớp của khóa không còn ở danh sách chờ. */
    @Test
    void studentWhoCompletedAClassOfTheCourseIsNotWaitingSoBulkRejects() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = classOf(course, 10);
        long cls = classOf(course, 10);
        var s = student(course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at, left_at) values (?, ?, ?, 'COMPLETED', null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                old, course, s.id());
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("bulk_rejected"))
                .andExpect(jsonPath("$.error.details.rejected[0].userId").value(s.id()))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_waiting"));
        assertEquals(0, active(cls));
    }

    // ---------- Toàn bộ hoặc không: rollback giữa lô ----------

    /** Lỗi unique ở người thứ 3 (sau khi 2 người đầu đã flush) phải rollback cả lô, không audit, không thông báo. */
    @Test
    void uniqueViolationMidBatchRollsBackEarlierRowsAuditAndNotifications() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        long otherCourse = course();
        long otherCls = classOf(otherCourse, 10);
        var a = student(course);
        var b = student(course);
        var z = student(course);
        // Dòng lệch: thuộc khóa khác nên kiểm tra trước không thấy, nhưng live_key trùng nên insert người thứ 3 vỡ unique.
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                otherCls, otherCourse, z.id(), course + ":" + z.id());
        int code = bulk(mgr, cls, List.of(a.id(), b.id(), z.id())).andReturn().getResponse().getStatus();
        assertEquals(409, code);
        assertEquals(0, active(cls));
        assertEquals(0, count("select count(*) from audit_logs where action = 'CLASS_MEMBER_ASSIGN' and target_id = ?", String.valueOf(cls)));
        Thread.sleep(200);
        assertEquals(0, count("select count(*) from notifications where user_id in (?, ?) and type = 'CLASS_ASSIGNED'", a.id(), b.id()));
    }

    @Test
    void rejectedBatchWritesNoAuditNoNotification() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        var a = student(course);
        var noBuy = register(newEmail(), PASSWORD);
        bulk(mgr, cls, List.of(a.id(), noBuy.id())).andExpect(status().isConflict());
        assertEquals(0, count("select count(*) from audit_logs where action = 'CLASS_MEMBER_ASSIGN' and target_id = ?", String.valueOf(cls)));
        assertEquals(0, count("select count(*) from notifications where user_id = ? and type = 'CLASS_ASSIGNED'", a.id()));
    }

    // ---------- Đồng thời (P0) ----------

    private List<Integer> race(List<Callable<Integer>> calls) throws Exception {
        var pool = Executors.newFixedThreadPool(calls.size());
        var gate = new CountDownLatch(1);
        List<Integer> codes = new ArrayList<>();
        try {
            var futures = calls.stream().map(c -> pool.submit(() -> {
                gate.await();
                return c.call();
            })).toList();
            gate.countDown();
            for (var f : futures) {
                codes.add(f.get());
            }
        } finally {
            pool.shutdown();
        }
        return codes;
    }

    @Test
    void concurrentBatchesNeverExceedCapacity() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        for (int round = 0; round < 5; round++) {
            long course = course();
            long cls = classOf(course, 3);
            List<List<Long>> groups = new ArrayList<>();
            for (int g = 0; g < 4; g++) {
                groups.add(List.of(student(course).id(), student(course).id()));
            }
            var codes = race(groups.stream().<Callable<Integer>>map(g -> () -> bulk(mgr, cls, g).andReturn().getResponse().getStatus()).toList());
            assertEquals(1, codes.stream().filter(c -> c == 201).count(), "round " + round + " codes " + codes);
            assertTrue(codes.stream().allMatch(c -> c == 201 || c == 409), "codes " + codes);
            assertEquals(2, active(cls), "round " + round);
        }
    }

    @Test
    void batchAndSingleAssignOfSameStudentToTwoClassesLeaveOneActiveSeat() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        for (int round = 0; round < 5; round++) {
            long course = course();
            long a = classOf(course, 50);
            long b = classOf(course, 50);
            List<Long> group = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                group.add(student(course).id());
            }
            long shared = group.get(9);
            var codes = race(List.of(
                    () -> bulk(mgr, a, group).andReturn().getResponse().getStatus(),
                    () -> call(HttpMethod.POST, "/api/admin/classes/" + b + "/members", mgr.accessToken(), Map.of("userId", shared))
                            .andReturn().getResponse().getStatus()));
            assertTrue(codes.stream().allMatch(c -> c == 201 || c == 409 || c == 200), "codes " + codes);
            assertEquals(1, count("select count(*) from class_members where user_id = ? and course_id = ? and status = 'ACTIVE'", shared, course),
                    "round " + round + " codes " + codes);
            long inA = active(a);
            assertTrue(inA == 0 || inA == 10, "lô phải toàn bộ hoặc không, có " + inA);
            assertEquals(inA == 10 ? 0 : 1, active(b), "codes " + codes);
        }
    }

    // ---------- weeklySlots ----------

    private void session(long classId, Instant start, int minutes, String kind, String st) {
        long staff = jdbc.queryForObject("select min(id) from users", Long.class);
        jdbc.update("insert into class_sessions (class_id, kind, student_id, mode, starts_at, ends_at, taught_by, status, created_by) values (?, ?, null, 'ONLINE', ?, ?, ?, ?, ?)",
                classId, kind, Timestamp.from(start), Timestamp.from(start.plus(minutes, ChronoUnit.MINUTES)), staff, st, staff);
    }

    private JsonNode slotsOf(Account mgr, long course, long cls) throws Exception {
        var rows = body(call(HttpMethod.GET, "/api/admin/classes?status=OPEN&courseId=" + course + "&limit=100", mgr.accessToken(), null)
                .andExpect(status().isOk())).get("data");
        for (var r : rows) {
            if (r.get("id").asLong() == cls) {
                return r.get("weeklySlots");
            }
        }
        throw new AssertionError("không thấy lớp " + cls);
    }

    private static Instant vn(LocalDate d, int h, int m) {
        return d.atTime(h, m).atZone(ClassService.VN).toInstant();
    }

    @Test
    void slotsUseVietnamDayAndTimeAcrossUtcAndLocalMidnight() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        LocalDate d = LocalDate.now(ClassService.VN).plusDays(3);
        session(cls, vn(d, 6, 0), 60, "GROUP", "SCHEDULED");      // 23:00 UTC ngày hôm trước
        session(cls, vn(d, 23, 30), 60, "GROUP", "SCHEDULED");    // kết thúc 00:30 VN ngày sau
        var slots = slotsOf(mgr, course, cls);
        assertEquals(2, slots.size(), slots.toString());
        int day = d.getDayOfWeek().getValue();
        for (var s : slots) {
            assertEquals(day, s.get("dayOfWeek").asInt(), slots.toString());
        }
        assertEquals("06:00", slots.get(0).get("start").asText());
        assertEquals("07:00", slots.get(0).get("end").asText());
        assertEquals("23:30", slots.get(1).get("start").asText());
        assertEquals("00:30", slots.get(1).get("end").asText());
    }

    @Test
    void futureClassIgnoresSessionsBeforeStartAndBeyond28Days() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        LocalDate today = LocalDate.now(ClassService.VN);
        jdbc.update("update classes set starts_on = ?, ends_on = ? where id = ?", today.plusDays(5), today.plusDays(90), cls);
        session(cls, vn(today.plusDays(2), 8, 0), 60, "GROUP", "SCHEDULED");   // trước ngày bắt đầu lớp
        session(cls, vn(today.plusDays(6), 19, 0), 90, "GROUP", "SCHEDULED");  // trong cửa sổ
        session(cls, vn(today.plusDays(13), 19, 0), 90, "GROUP", "SCHEDULED"); // lặp tuần sau: gộp
        session(cls, vn(today.plusDays(30), 10, 0), 60, "GROUP", "SCHEDULED"); // quá 28 ngày
        session(cls, Instant.now().minus(2, ChronoUnit.HOURS), 60, "GROUP", "SCHEDULED"); // đã qua
        var slots = slotsOf(mgr, course, cls);
        assertEquals(1, slots.size(), slots.toString());
        assertEquals(today.plusDays(6).getDayOfWeek().getValue(), slots.get(0).get("dayOfWeek").asInt());
        assertEquals("19:00", slots.get(0).get("start").asText());
        assertEquals("20:30", slots.get(0).get("end").asText());
    }

    @Test
    void sameDayDifferentTimesAreSeparateSlotsSortedByDayThenStart() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        LocalDate d = LocalDate.now(ClassService.VN).plusDays(1);
        session(cls, vn(d.plusDays(1), 9, 0), 60, "GROUP", "SCHEDULED");
        session(cls, vn(d, 19, 0), 60, "GROUP", "SCHEDULED");
        session(cls, vn(d, 8, 0), 60, "GROUP", "SCHEDULED");
        session(cls, vn(d, 8, 0).plus(7, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED"); // cùng giờ bắt đầu, khác giờ kết thúc
        var slots = slotsOf(mgr, course, cls);
        assertEquals(4, slots.size(), slots.toString());
        for (int i = 1; i < slots.size(); i++) {
            var p = slots.get(i - 1);
            var c = slots.get(i);
            String pk = p.get("dayOfWeek").asInt() + p.get("start").asText() + p.get("end").asText();
            String ck = c.get("dayOfWeek").asInt() + c.get("start").asText() + c.get("end").asText();
            assertTrue(pk.compareTo(ck) < 0, slots.toString());
        }
    }

    @Test
    void teacherClassListDoesNotLeakOrBreakWithSlotsField() throws Exception {
        var teacher = withRole("TEACHER");
        long course = course();
        long cls = classOf(course, 10);
        staffOf(cls, teacher, "TEACHER");
        session(cls, vn(LocalDate.now(ClassService.VN).plusDays(1), 19, 0), 60, "GROUP", "SCHEDULED");
        call(HttpMethod.GET, "/api/teaching/classes", teacher.accessToken(), null).andExpect(status().isOk());
    }

    private long listSql(int classes) throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        long course = course();
        LocalDate d = LocalDate.now(ClassService.VN).plusDays(1);
        for (int c = 0; c < classes; c++) {
            long cls = classOf(course, 10);
            staffOf(cls, teacher, "TEACHER");
            memberOf(cls, course);
            for (int i = 0; i < 4; i++) {
                session(cls, vn(d.plusDays(i * 3L), 8 + c % 10, 0), 60, "GROUP", "SCHEDULED");
            }
        }
        String url = "/api/admin/classes?status=OPEN&courseId=" + course + "&limit=100";
        call(HttpMethod.GET, url, mgr.accessToken(), null).andExpect(status().isOk());
        D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0] = 0;
        var rows = body(call(HttpMethod.GET, url, mgr.accessToken(), null).andExpect(status().isOk())).get("data");
        assertEquals(classes, rows.size());
        for (var r : rows) {
            assertTrue(r.get("weeklySlots").size() > 0);
        }
        return D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0];
    }

    @Test
    void classListWithSlotsDoesNotIssueQueriesPerClass() throws Exception {
        long small = listSql(2);
        long big = listSql(20);
        System.out.printf("[tester] class list SQL: 2 lớp -> %d, 20 lớp -> %d%n", small, big);
        assertTrue(small > 0);
        assertTrue(big <= small + 1, "N+1: " + small + " -> " + big);
    }

    /** Lô 50 người: số câu SQL không tăng theo số người ngoài các câu insert/audit bắt buộc (không truy vấn đọc từng người). */
    @Test
    void bulkReadsArePerBatchNotPerPerson() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long[] sql = new long[2];
        int[] sizes = {5, 40};
        for (int k = 0; k < 2; k++) {
            long course = course();
            long cls = classOf(course, 50);
            List<Long> group = new ArrayList<>();
            for (int i = 0; i < sizes[k]; i++) {
                group.add(student(course).id());
            }
            group.add(register(newEmail(), PASSWORD).id()); // một người chưa mua: bị từ chối trước khi ghi
            D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0] = 0;
            bulk(mgr, cls, group).andExpect(status().isConflict());
            sql[k] = D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0];
        }
        System.out.printf("[tester] bulk rejected SQL: 6 người -> %d, 41 người -> %d%n", sql[0], sql[1]);
        assertTrue(sql[1] <= sql[0] + 1, "N+1 khi kiểm tra: " + sql[0] + " -> " + sql[1]);
    }
}
