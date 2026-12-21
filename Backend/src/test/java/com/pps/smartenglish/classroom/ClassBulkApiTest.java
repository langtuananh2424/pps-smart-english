package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.ClassService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** FR-CLS-03 (D-243): xếp nhiều học viên một lần, toàn bộ hoặc không; D-244: lịch tuần trong danh sách lớp. */
class ClassBulkApiTest extends ClassTestBase {

    private void enroll(Account s, long courseId, String expiresSql) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, "
                + expiresSql + ")", s.id(), courseId);
    }

    private Account student(long courseId) throws Exception {
        var s = register(newEmail(), PASSWORD);
        enroll(s, courseId, "null");
        return s;
    }

    private long classOf(long courseId, int capacity) {
        long id = newClass(courseId);
        jdbc.update("update classes set capacity = ? where id = ?", capacity, id);
        return id;
    }

    private ResultActionsHolder bulk(Account mgr, long classId, List<Long> ids) throws Exception {
        return new ResultActionsHolder(call(HttpMethod.POST, "/api/admin/classes/" + classId + "/members/bulk", mgr.accessToken(), Map.of("userIds", ids)));
    }

    private record ResultActionsHolder(org.springframework.test.web.servlet.ResultActions r) {}

    private long active(long classId) {
        return count("select count(*) from class_members where class_id = ? and status = 'ACTIVE'", classId);
    }

    @Test
    void bulkAssignsEveryoneWithNotifications() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 5);
        var a = student(course);
        var b = student(course);
        bulk(mgr, cls, List.of(a.id(), b.id(), a.id())).r().andExpect(status().isCreated())
                .andExpect(jsonPath("$.assigned").value(2)).andExpect(jsonPath("$.members", hasSize(2)));
        assertEquals(2, active(cls));
        assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'CLASS_ASSIGNED'", a.id()));
        assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'CLASS_ASSIGNED'", b.id()));
    }

    @Test
    void notEnoughSeatsWritesNothing() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 2);
        var a = student(course);
        var b = student(course);
        var c = student(course);
        bulk(mgr, cls, List.of(a.id(), b.id(), c.id())).r().andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("bulk_rejected")).andExpect(jsonPath("$.error.details.seatsLeft").value(2))
                .andExpect(jsonPath("$.error.details.requested").value(3)).andExpect(jsonPath("$.error.details.rejected", hasSize(0)));
        assertEquals(0, active(cls));
    }

    @Test
    void oneBadPersonRejectsTheWholeBatch() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 10);
        long other = classOf(course, 10);
        var ok = student(course);
        var noBuy = register(newEmail(), PASSWORD);
        var expired = register(newEmail(), PASSWORD);
        enroll(expired, course, "CURRENT_TIMESTAMP + INTERVAL '-1' DAY");
        var placed = student(course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                other, course, placed.id(), course + ":" + placed.id());
        bulk(mgr, cls, List.of(ok.id(), noBuy.id(), expired.id(), placed.id(), 999999999L)).r().andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("bulk_rejected"))
                .andExpect(jsonPath("$.error.details.rejected", hasSize(4)))
                .andExpect(jsonPath("$.error.details.rejected[0].userId").value(noBuy.id()))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_eligible"))
                .andExpect(jsonPath("$.error.details.rejected[1].reason").value("not_eligible"))
                .andExpect(jsonPath("$.error.details.rejected[2].reason").value("already_in_class"))
                .andExpect(jsonPath("$.error.details.rejected[3].reason").value("not_student"));
        assertEquals(0, active(cls));
    }

    @Test
    void closedClassEmptyAndTooManyAreRejected() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = classOf(course, 100);
        var a = student(course);
        bulk(mgr, cls, List.of()).r().andExpect(status().isBadRequest());
        List<Long> many = new ArrayList<>();
        for (long i = 1; i <= 51; i++) {
            many.add(i);
        }
        bulk(mgr, cls, many).r().andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/close", mgr.accessToken(), null).andExpect(status().isOk());
        bulk(mgr, cls, List.of(a.id())).r().andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("class_closed"));
    }

    @Test
    void listShowsWeeklySlotsFromUpcomingGroupSessionsOnly() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        name(teacher, "Cô Lan");
        long course = course();
        long cls = classOf(course, 10);
        staffOf(cls, teacher, "TEACHER");
        long empty = classOf(course, 10);
        var stu = student(course);
        // Ngày mai 19:00-20:30 giờ VN lặp hai tuần (gộp một khung) và ngày kia 18:00-19:00.
        Instant d1 = LocalDate.now(ClassService.VN).plusDays(1).atTime(19, 0).atZone(ClassService.VN).toInstant();
        Instant d2 = LocalDate.now(ClassService.VN).plusDays(2).atTime(18, 0).atZone(ClassService.VN).toInstant();
        session(cls, d1, 90, "GROUP", "SCHEDULED", null);
        session(cls, d1.plus(7, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED", null);
        session(cls, d2, 60, "GROUP", "SCHEDULED", null);
        session(cls, d2.plus(1, ChronoUnit.DAYS), 90, "GROUP", "CANCELLED", null);
        session(cls, d2.plus(2, ChronoUnit.DAYS), 90, "TUTORING", "SCHEDULED", stu.id());
        session(cls, d2.plus(60, ChronoUnit.DAYS), 90, "GROUP", "SCHEDULED", null);
        var rows = body(call(HttpMethod.GET, "/api/admin/classes?status=OPEN&courseId=" + course, mgr.accessToken(), null).andExpect(status().isOk())).get("data");
        int found = 0;
        for (var row : rows) {
            var slots = row.get("weeklySlots");
            if (row.get("id").asLong() == empty) {
                assertEquals(0, slots.size());
                continue;
            }
            found++;
            assertEquals(2, slots.size());
            int day1 = d1.atZone(ClassService.VN).getDayOfWeek().getValue();
            int day2 = d2.atZone(ClassService.VN).getDayOfWeek().getValue();
            assertEquals(Math.min(day1, day2), slots.get(0).get("dayOfWeek").asInt());
            var s1 = slotAt(slots, day1);
            assertEquals("19:00", s1.get("start").asText());
            assertEquals("20:30", s1.get("end").asText());
            var s2 = slotAt(slots, day2);
            assertEquals("18:00", s2.get("start").asText());
            assertEquals("19:00", s2.get("end").asText());
            assertEquals("Cô Lan", row.get("teacher").get("displayName").asText());
        }
        assertEquals(1, found);
    }

    private com.fasterxml.jackson.databind.JsonNode slotAt(com.fasterxml.jackson.databind.JsonNode slots, int day) {
        for (var s : slots) {
            if (s.get("dayOfWeek").asInt() == day) {
                return s;
            }
        }
        throw new AssertionError("no slot for day " + day);
    }

    private void session(long classId, Instant start, int minutes, String kind, String status, Long studentId) {
        long staff = jdbc.queryForObject("select min(id) from users", Long.class);
        jdbc.update("insert into class_sessions (class_id, kind, student_id, mode, starts_at, ends_at, taught_by, status, created_by) values (?, ?, ?, 'ONLINE', ?, ?, ?, ?, ?)",
                classId, kind, studentId, java.sql.Timestamp.from(start), java.sql.Timestamp.from(start.plus(minutes, ChronoUnit.MINUTES)), staff, status, staff);
    }
}
