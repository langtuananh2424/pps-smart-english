package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester #197 (D-246, FR-CLS-02, FR-CLS-03, FR-SES-03): phân quyền cài đặt, nhật ký, payload cũ, luật xếp ở hai chế độ,
 * nhiều bản ghi COMPLETED, đua nhau khi bật (P0), phân trang danh sách chờ và không N+1 khi lô có nhiều lý do.
 */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.pps.smartenglish.classroom.D180ScheduleQueryCountTesterTest$ThreadSqlCounter")
class ClassReassignCompletedTesterTest extends ClassTestBase {

    private static final String SETTINGS = "/api/admin/classes/settings";

    @AfterEach
    void reset() {
        jdbc.update("update class_settings set allow_reassign_completed = false, reminder_minutes = 60 where id = 1");
    }

    private void setFlag(boolean on) {
        jdbc.update("update class_settings set allow_reassign_completed = ? where id = 1", on);
    }

    private Account student(long courseId, Instant expiresAt) throws Exception {
        var s = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?)",
                s.id(), courseId, expiresAt == null ? null : Timestamp.from(expiresAt));
        return s;
    }

    private Account student(long courseId) throws Exception {
        return student(courseId, null);
    }

    private void completed(long classId, long courseId, long userId) {
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at, left_at) values (?, ?, ?, 'COMPLETED', null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                classId, courseId, userId);
    }

    private void activeIn(long classId, long courseId, long userId) {
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                classId, courseId, userId, courseId + ":" + userId);
    }

    private ResultActions assign(Account mgr, long classId, long userId) throws Exception {
        return call(HttpMethod.POST, "/api/admin/classes/" + classId + "/members", mgr.accessToken(), Map.of("userId", userId));
    }

    private ResultActions bulk(Account mgr, long classId, List<Long> ids) throws Exception {
        return call(HttpMethod.POST, "/api/admin/classes/" + classId + "/members/bulk", mgr.accessToken(), Map.of("userIds", ids));
    }

    private JsonNode waiting(Account mgr, long course, String extra) throws Exception {
        return body(call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + extra, mgr.accessToken(), null).andExpect(status().isOk()));
    }

    private List<Long> waitingIds(Account mgr, long course) throws Exception {
        List<Long> ids = new ArrayList<>();
        waiting(mgr, course, "&limit=100&page=1").get("data").forEach(r -> ids.add(r.get("userId").asLong()));
        return ids;
    }

    // ---------- Phân quyền, nhật ký, payload ----------

    @Test
    void onlyClassManageCanReadOrChangeSettings() throws Exception {
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, assistant, "ASSISTANT");
        var s = student(course);
        var body = Map.of("reminderMinutes", 60, "allowReassignCompleted", true);
        for (var who : List.of(teacher, assistant, s)) {
            call(HttpMethod.GET, SETTINGS, who.accessToken(), null).andExpect(status().isForbidden());
            call(HttpMethod.PUT, SETTINGS, who.accessToken(), body).andExpect(status().isForbidden());
        }
        send(MockMvcRequestBuilders.put(SETTINGS).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), null)
                .andExpect(status().isUnauthorized());
        assertEquals(0, count("select count(*) from class_settings where allow_reassign_completed = true"));
        // ADMIN cũng có class.manage
        call(HttpMethod.PUT, SETTINGS, withRole("ADMIN").accessToken(), body).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowReassignCompleted").value(true));
    }

    @Test
    void auditRowRecordsActorAndBeforeAfterFlag() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long last = count("select coalesce(max(id), 0) from audit_logs");
        call(HttpMethod.PUT, SETTINGS, mgr.accessToken(), Map.of("reminderMinutes", 60, "allowReassignCompleted", true)).andExpect(status().isOk());
        var row = jdbc.queryForMap("select actor_id, target_type, target_id, before_value::text b, after_value::text a from audit_logs "
                + "where action = 'CLASS_SETTINGS_UPDATE' and id > ? order by id desc limit 1", last);
        assertEquals(mgr.id(), ((Number) row.get("actor_id")).longValue());
        assertEquals("CLASS_SETTINGS", row.get("target_type"));
        assertEquals("1", row.get("target_id"));
        JsonNode before = json.readTree((String) row.get("b"));
        JsonNode after = json.readTree((String) row.get("a"));
        assertEquals(false, before.get("allowReassignCompleted").asBoolean());
        assertEquals(true, after.get("allowReassignCompleted").asBoolean());
        assertEquals(60, after.get("reminderMinutes").asInt());
    }

    @Test
    void oldPayloadOrExplicitNullKeepsFlagInBothStates() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        // tắt + payload cũ: vẫn tắt
        call(HttpMethod.PUT, SETTINGS, mgr.accessToken(), Map.of("reminderMinutes", 60, "assignmentReminderHours", 24)).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowReassignCompleted").value(false));
        setFlag(true);
        send(MockMvcRequestBuilders.put(SETTINGS).contentType(MediaType.APPLICATION_JSON).content("{\"reminderMinutes\":60,\"allowReassignCompleted\":null}"),
                mgr.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.allowReassignCompleted").value(true));
        assertEquals(1, count("select count(*) from class_settings where id = 1 and allow_reassign_completed = true"));
    }

    @Test
    void malformedFlagIs400AndChangesNothing() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long audits = count("select count(*) from audit_logs where action = 'CLASS_SETTINGS_UPDATE'");
        for (String bad : List.of("\"bật\"", "{}", "[true]")) {
            int code = send(MockMvcRequestBuilders.put(SETTINGS).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reminderMinutes\":60,\"allowReassignCompleted\":" + bad + "}"), mgr.accessToken()).andReturn().getResponse().getStatus();
            assertEquals(400, code, "giá trị " + bad);
        }
        // reminderMinutes sai thì không đổi cờ dù cờ hợp lệ
        call(HttpMethod.PUT, SETTINGS, mgr.accessToken(), Map.of("reminderMinutes", 1, "allowReassignCompleted", true)).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from class_settings where allow_reassign_completed = true"));
        assertEquals(audits, count("select count(*) from audit_logs where action = 'CLASS_SETTINGS_UPDATE'"));
    }

    // ---------- Luật xếp ở hai chế độ ----------

    @Test
    void deletedAccountRejectedWhenOnInSingleBulkAndWaiting() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = newClass(course);
        long cls = newClass(course);
        var gone = student(course);
        var goneGrad = student(course);
        completed(old, course, goneGrad.id());
        jdbc.update("update users set status = 'DELETED' where id in (?, ?)", gone.id(), goneGrad.id());
        setFlag(true);
        for (var s : List.of(gone, goneGrad)) {
            assign(mgr, cls, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_waiting"));
        }
        bulk(mgr, cls, List.of(gone.id(), goneGrad.id())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.rejected", hasSize(2)))
                .andExpect(jsonPath("$.error.details.rejected[*].reason", not(hasItem("already_in_class"))))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_waiting"))
                .andExpect(jsonPath("$.error.details.rejected[1].reason").value("not_waiting"));
        assertTrue(waitingIds(mgr, course).stream().noneMatch(id -> id == gone.id() || id == goneGrad.id()));
        assertEquals(0, count("select count(*) from class_members where class_id = ?", cls));
    }

    @Test
    void expiredEnrollmentStillNotEligibleWhenOn() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = newClass(course);
        long cls = newClass(course);
        var s = student(course, Instant.now().minus(1, ChronoUnit.DAYS));
        completed(old, course, s.id());
        setFlag(true);
        assign(mgr, cls, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_enrolled"));
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_eligible"));
        assertTrue(!waitingIds(mgr, course).contains(s.id()));
        // enrollment trạng thái EXPIRED cũng vậy
        var t = student(course);
        completed(old, course, t.id());
        jdbc.update("update user_course_enrollments set status = 'EXPIRED' where user_id = ?", t.id());
        assign(mgr, cls, t.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_enrolled"));
        assertTrue(!waitingIds(mgr, course).contains(t.id()));
    }

    @Test
    void activeInAnotherClassStillAlreadyInClassWhenOnEvenWithCompletedHistory() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = newClass(course);
        long current = newClass(course);
        long cls = newClass(course);
        var s = student(course);
        completed(old, course, s.id());
        activeIn(current, course, s.id());
        setFlag(true);
        assign(mgr, cls, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("already_in_class"));
        bulk(mgr, cls, List.of(s.id())).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.rejected[0].reason").value("already_in_class"));
        assertTrue(!waitingIds(mgr, course).contains(s.id()));
    }

    /** COMPLETED ở khóa A không ảnh hưởng khóa B và ngược lại: luật theo từng khóa. */
    @Test
    void completedInCourseAAndActiveInCourseBAreIndependent() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long a = course();
        long b = course();
        long oldA = newClass(a);
        long clsA = newClass(a);
        long clsB = newClass(b);
        long clsB2 = newClass(b);
        var s = student(a);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP)", s.id(), b);
        completed(oldA, a, s.id());
        activeIn(clsB, b, s.id());

        // tắt: A chặn not_waiting, B vẫn đang học
        assertTrue(!waitingIds(mgr, a).contains(s.id()));
        assign(mgr, clsA, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_waiting"));
        // bật: A hiện lại đúng một dòng với tên lớp, B vẫn không hiện, xếp A được, xếp thêm B vẫn already_in_class
        setFlag(true);
        var rows = waiting(mgr, a, "&limit=100&page=1").get("data");
        int hits = 0;
        for (var r : rows) {
            if (r.get("userId").asLong() == s.id()) {
                hits++;
                assertEquals(a, r.get("courseId").asLong());
            }
        }
        assertEquals(1, hits);
        assertTrue(!waitingIds(mgr, b).contains(s.id()));
        assign(mgr, clsA, s.id()).andExpect(status().isCreated());
        assign(mgr, clsB2, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("already_in_class"));
        assertEquals(1, count("select count(*) from class_members where user_id = ? and course_id = ? and status = 'ACTIVE'", s.id(), a));
        assertEquals(1, count("select count(*) from class_members where user_id = ? and course_id = ? and status = 'ACTIVE'", s.id(), b));
    }

    /** Nhiều lớp COMPLETED và cả TRANSFERRED/WITHDRAWN: đúng một dòng chờ, tên lớp COMPLETED mới nhất. */
    @Test
    void multipleHistoryRowsGiveOneWaitingRowWithLatestCompletedName() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long first = newClass(course);
        long second = newClass(course);
        long moved = newClass(course);
        jdbc.update("update classes set name = 'Khóa 1 đợt đầu' where id = ?", first);
        jdbc.update("update classes set name = 'Khóa 1 đợt hai' where id = ?", second);
        var s = student(course);
        completed(first, course, s.id());
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at, left_at) values (?, ?, ?, 'TRANSFERRED', null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                moved, course, s.id());
        completed(second, course, s.id());
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at, left_at) values (?, ?, ?, 'WITHDRAWN', null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                moved, course, s.id());
        var other = student(course);
        setFlag(true);
        JsonNode page = waiting(mgr, course, "&limit=100&page=1");
        List<JsonNode> mine = new ArrayList<>();
        page.get("data").forEach(r -> {
            if (r.get("userId").asLong() == s.id()) {
                mine.add(r);
            }
        });
        assertEquals(1, mine.size(), "không được nhân dòng theo số bản ghi lớp");
        assertEquals("Khóa 1 đợt hai", mine.get(0).get("completedClassName").asText());
        assertEquals(2, page.get("total").asLong());
        assertEquals(2, page.get("data").size());
        assertTrue(waitingIds(mgr, course).contains(other.id()));
    }

    /** Bật, xếp lại, rồi tắt: người vừa xếp vẫn học bình thường, chuyển lớp và rút được, không quay lại danh sách chờ. */
    @Test
    void toggleOffAfterReplacementKeepsStudentWorking() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = newClass(course);
        long cls = newClass(course);
        long other = newClass(course);
        var s = student(course);
        completed(old, course, s.id());
        setFlag(true);
        assign(mgr, cls, s.id()).andExpect(status().isCreated());
        setFlag(false);
        assertTrue(!waitingIds(mgr, course).contains(s.id()));
        // lịch sử giữ cả lớp đã học xong lẫn lớp mới
        call(HttpMethod.GET, "/api/admin/classes/students/" + s.id() + "/history", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].status", hasItem("COMPLETED"))).andExpect(jsonPath("$[*].status", hasItem("ACTIVE")));
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members/" + s.id() + "/transfer", mgr.accessToken(), Map.of("toClassId", other))
                .andExpect(status().isOk());
        assertEquals(1, count("select count(*) from class_members where user_id = ? and course_id = ? and status = 'ACTIVE' and class_id = ?", s.id(), course, other));
        call(HttpMethod.DELETE, "/api/admin/classes/" + other + "/members/" + s.id(), mgr.accessToken(), null).andExpect(status().isOk());
        // đã rút nhưng có COMPLETED, cài đặt tắt: không vào danh sách chờ, xếp lại bị từ chối
        assertTrue(!waitingIds(mgr, course).contains(s.id()));
        assign(mgr, cls, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_waiting"));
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
    void twoSingleAssignsOfSameGraduateIntoTwoClassesLeaveOneActive() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        setFlag(true);
        for (int round = 0; round < 5; round++) {
            long course = course();
            long old = newClass(course);
            long a = newClass(course);
            long b = newClass(course);
            var s = student(course);
            completed(old, course, s.id());
            var codes = race(List.of(
                    () -> assign(mgr, a, s.id()).andReturn().getResponse().getStatus(),
                    () -> assign(mgr, b, s.id()).andReturn().getResponse().getStatus()));
            assertEquals(1, codes.stream().filter(c -> c == 201).count(), "round " + round + " codes " + codes);
            assertEquals(1, codes.stream().filter(c -> c == 409).count(), "round " + round + " codes " + codes);
            assertEquals(1, count("select count(*) from class_members where user_id = ? and course_id = ? and status = 'ACTIVE'", s.id(), course));
            assertEquals(1, count("select count(*) from audit_logs where action = 'CLASS_MEMBER_ASSIGN' and after_value->>'userId' = ?",
                    String.valueOf(s.id())), "chỉ một dòng nhật ký xếp");
        }
    }

    // ---------- Danh sách chờ: tổng, phân trang ----------

    @Test
    void waitingTotalAndPagingFollowFlagWithoutGapsOrDuplicates() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long old = newClass(course);
        Set<Long> fresh = new HashSet<>();
        Set<Long> grads = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            fresh.add(student(course).id());
            var g = student(course);
            completed(old, course, g.id());
            completed(newClass(course), course, g.id()); // hai lớp đã học xong, không được nhân dòng
            grads.add(g.id());
        }
        assertEquals(3, waiting(mgr, course, "&limit=1&page=1").get("total").asLong());
        assertEquals(fresh, collectPages(mgr, course, 3));
        setFlag(true);
        assertEquals(6, waiting(mgr, course, "&limit=1&page=1").get("total").asLong());
        Set<Long> all = new HashSet<>(fresh);
        all.addAll(grads);
        assertEquals(all, collectPages(mgr, course, 6));
        // tìm kiếm cũng áp dụng cờ
        jdbc.update("update user_profiles set display_name = 'Zq197 Da Xong' where user_id = ?", grads.iterator().next());
        var hit = waiting(mgr, course, "&page=1&q=" + "zq197");
        assertEquals(1, hit.get("total").asLong());
        setFlag(false);
        assertEquals(0, waiting(mgr, course, "&page=1&q=" + "zq197").get("total").asLong());
    }

    private Set<Long> collectPages(Account mgr, long course, int expected) throws Exception {
        Set<Long> seen = new HashSet<>();
        for (int p = 1; p <= expected; p++) {
            var data = waiting(mgr, course, "&limit=1&page=" + p).get("data");
            assertEquals(1, data.size(), "trang " + p);
            assertTrue(seen.add(data.get(0).get("userId").asLong()), "trùng ở trang " + p);
        }
        assertEquals(0, waiting(mgr, course, "&limit=1&page=" + (expected + 1)).get("data").size());
        return seen;
    }

    // ---------- Không N+1 khi lô có nhiều lý do ----------

    private long bulkSql(Account mgr, long cls, List<Long> ids) throws Exception {
        D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0] = 0;
        bulk(mgr, cls, ids).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.rejected", hasSize(ids.size() - ids.size() / 5)));
        return D180ScheduleQueryCountTesterTest.ThreadSqlCounter.COUNT.get()[0];
    }

    /** n người, chia đều 5 nhóm: chưa mua, đang học lớp khác, đã học xong (cài đặt tắt), đã xóa, hợp lệ. */
    private List<Long> mixed(long course, int perGroup) throws Exception {
        long old = newClass(course);
        long other = newClass(course);
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < perGroup; i++) {
            ids.add(register(newEmail(), PASSWORD).id());
            var act = student(course);
            activeIn(other, course, act.id());
            ids.add(act.id());
            var g = student(course);
            completed(old, course, g.id());
            ids.add(g.id());
            var d = student(course);
            jdbc.update("update users set status = 'DELETED' where id = ?", d.id());
            ids.add(d.id());
            ids.add(student(course).id());
        }
        return ids;
    }

    @Test
    void bulkWithMixedReasonsUsesConstantQueries() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = newClass(course);
        jdbc.update("update classes set capacity = 100 where id = ?", cls);
        long small = bulkSql(mgr, cls, mixed(course, 1));
        long big = bulkSql(mgr, cls, mixed(course, 10));
        System.out.printf("[tester] bulk mixed 5 -> %d SQL, 50 -> %d SQL%n", small, big);
        assertEquals(small, big, "số câu SQL phải không đổi theo số học viên");
        assertEquals(0, count("select count(*) from class_members where class_id = ?", cls));
    }
}
