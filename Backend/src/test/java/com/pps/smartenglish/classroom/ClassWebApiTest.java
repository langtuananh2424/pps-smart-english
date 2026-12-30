package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** D-180 (B1, B2, B4, B5, B6, B7, B10, B11): danh sách chọn, hàng chờ, chuyên cần, ghi chú, tên người thực hiện. */
class ClassWebApiTest extends ClassTestBase {

    private void enroll(Account s, long courseId, Instant purchasedAt) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, created_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, ?)",
                s.id(), courseId, Timestamp.from(purchasedAt));
    }

    @Test
    void lookupsAreManagerOnlyAndFiltered() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        var assistant = withRole("ASSISTANT");
        long classBased = course();
        long draft = insert("courses", Map.of("slug", "web-d-" + System.nanoTime(), "title", "Bản nháp", "status", "DRAFT", "delivery_mode", "CLASS_BASED"));
        long self = insert("courses", Map.of("slug", "web-s-" + System.nanoTime(), "title", "Tự học", "status", "PUBLISHED", "delivery_mode", "SELF_PACED"));
        call(HttpMethod.GET, "/api/admin/classes/courses", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) classBased))).andExpect(jsonPath("$[*].id", hasItem((int) draft)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) self)))).andExpect(jsonPath("$[0].slug").exists());

        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=TEACHER", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].userId", hasItem((int) teacher.id()))).andExpect(jsonPath("$[*].userId", not(hasItem((int) assistant.id()))));
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=ASSISTANT", mgr.accessToken(), null)
                .andExpect(jsonPath("$[*].userId", hasItem((int) assistant.id()))).andExpect(jsonPath("$[0].email").exists());
        jdbc.update("update users set status = 'LOCKED' where id = ?", assistant.id());
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=ASSISTANT", mgr.accessToken(), null)
                .andExpect(jsonPath("$[*].userId", not(hasItem((int) assistant.id()))));
        call(HttpMethod.GET, "/api/admin/classes/staff-candidates?role=ADMIN", mgr.accessToken(), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.role").exists());

        for (String url : List.of("/api/admin/classes/courses", "/api/admin/classes/staff-candidates?role=TEACHER", "/api/admin/classes/schedule")) {
            call(HttpMethod.GET, url, teacher.accessToken(), null).andExpect(status().isForbidden());
        }
    }

    @Test
    void waitingListOldestPurchaseFirstAndStudentOwnWaiting() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = newClass(course);
        var late = register(newEmail(), PASSWORD);
        var early = register(newEmail(), PASSWORD);
        var mid = register(newEmail(), PASSWORD);
        Instant now = Instant.now();
        enroll(late, course, now.minus(1, ChronoUnit.DAYS));
        enroll(early, course, now.minus(10, ChronoUnit.DAYS));
        enroll(mid, course, now.minus(5, ChronoUnit.DAYS));

        call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course, mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(3))).andExpect(jsonPath("$.data[0].userId").value(early.id()))
                .andExpect(jsonPath("$.data[1].userId").value(mid.id())).andExpect(jsonPath("$.data[2].userId").value(late.id()));

        var page1 = body(call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + "&limit=2", mgr.accessToken(), null));
        assertEquals(early.id(), page1.at("/data/0/userId").asLong());
        String cursor = page1.get("nextCursor").asText();
        call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + "&limit=2&cursor=" + cursor, mgr.accessToken(), null)
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].userId").value(late.id()))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
        // D-223: theo số trang và tìm theo tên
        call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + "&limit=2&page=2", mgr.accessToken(), null)
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].userId").value(late.id())).andExpect(jsonPath("$.total").value(3));
        name(mid, "Học_viên Giữa");
        call(HttpMethod.GET, "/api/admin/classes/waiting?courseId=" + course + "&page=1&q=học_vi", mgr.accessToken(), null)
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].userId").value(mid.id())).andExpect(jsonPath("$.total").value(1));

        call(HttpMethod.GET, "/api/me/classes/waiting", mid.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].courseId").value(course)).andExpect(jsonPath("$[0].courseTitle").exists())
                .andExpect(jsonPath("$[0].purchasedAt").exists());
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", mid.id())).andExpect(status().isCreated());
        call(HttpMethod.GET, "/api/me/classes/waiting", mid.accessToken(), null).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void classListByPageAndSearchByNameOrTeacher() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long first = newClass(course);
        long second = newClass(course);
        var teacher = withRole("TEACHER");
        name(teacher, "Cô Thu Hà");
        staffOf(first, teacher, "TEACHER");
        String base = "/api/admin/classes?courseId=" + course;
        call(HttpMethod.GET, base + "&limit=1&page=1", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(second)).andExpect(jsonPath("$.total").value(2));
        call(HttpMethod.GET, base + "&limit=1&page=2", mgr.accessToken(), null).andExpect(jsonPath("$.data[0].id").value(first));
        call(HttpMethod.GET, base + "&page=1&q=thu h", mgr.accessToken(), null)
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].id").value(first)).andExpect(jsonPath("$.total").value(1));
        jdbc.update("update classes set name = 'Lớp 100% zq' where id = ?", second);
        call(HttpMethod.GET, base + "&page=1&q=0% ZQ", mgr.accessToken(), null)
                .andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].id").value(second));
    }

    @Test
    void attendanceSummaryAndNotesWithNames() throws Exception {
        long course = course();
        long cls = newClass(course);
        long otherCourse = course();
        long other = newClass(otherCourse);
        var teacher = withRole("TEACHER");
        name(teacher, "Cô Hoa");
        staffOf(cls, teacher, "TEACHER");
        var s = memberOf(cls, course);
        var excusedOnly = memberOf(cls, course);
        var none = memberOf(cls, course);
        var stranger = memberOf(other, otherCourse);
        long[] sessions = new long[4];
        for (int i = 0; i < 4; i++) {
            sessions[i] = createGroup(teacher, cls, at(-(600 + i * 120)), 60);
        }
        String[] st = {"PRESENT", "LATE", "ABSENT", "EXCUSED"};
        for (int i = 0; i < 4; i++) {
            var marks = new java.util.ArrayList<Map<String, Object>>();
            marks.add(Map.of("userId", s.id(), "status", st[i]));
            if (i == 3) {
                marks.add(Map.of("userId", excusedOnly.id(), "status", "EXCUSED"));
            }
            call(HttpMethod.PUT, "/api/classes/" + cls + "/sessions/" + sessions[i] + "/attendance", teacher.accessToken(), Map.of("marks", marks))
                    .andExpect(status().isOk());
        }
        String url = "/api/classes/" + cls + "/attendance/me";
        // (1 có mặt + 1 trễ) / (4 buổi - 1 có phép) = 2/3
        call(HttpMethod.GET, url, s.accessToken(), null).andExpect(status().isOk()).andExpect(jsonPath("$.present").value(1))
                .andExpect(jsonPath("$.late").value(1)).andExpect(jsonPath("$.absent").value(1)).andExpect(jsonPath("$.excused").value(1))
                .andExpect(jsonPath("$.marked").value(4)).andExpect(jsonPath("$.ratePercent").value(67));
        call(HttpMethod.GET, url, excusedOnly.accessToken(), null).andExpect(jsonPath("$.marked").value(1)).andExpect(jsonPath("$.ratePercent").value(nullValue()));
        call(HttpMethod.GET, url, none.accessToken(), null).andExpect(jsonPath("$.marked").value(0)).andExpect(jsonPath("$.ratePercent").value(nullValue()));
        call(HttpMethod.GET, url, stranger.accessToken(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, url, teacher.accessToken(), null).andExpect(status().isNotFound());

        // ghi chú: lần đầu, rồi chỉ đổi ghi chú thì vào lịch sử kèm tên người sửa
        String att = "/api/classes/" + cls + "/sessions/" + sessions[0] + "/attendance";
        call(HttpMethod.PUT, att, teacher.accessToken(), Map.of("marks", List.of(Map.of("userId", s.id(), "status", "PRESENT", "note", "Đến sớm"))))
                .andExpect(status().isOk());
        call(HttpMethod.GET, att, teacher.accessToken(), null).andExpect(jsonPath("$[?(@.userId==" + s.id() + ")].note").value(hasItem("Đến sớm")))
                .andExpect(jsonPath("$[?(@.userId==" + s.id() + ")].markedByName").value(hasItem("Cô Hoa")));
        call(HttpMethod.GET, att + "/history", teacher.accessToken(), null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].oldStatus").value("PRESENT")).andExpect(jsonPath("$[0].newStatus").value("PRESENT"))
                .andExpect(jsonPath("$[0].oldNote").value(nullValue())).andExpect(jsonPath("$[0].newNote").value("Đến sớm"))
                .andExpect(jsonPath("$[0].changedByName").value("Cô Hoa"));
        // gửi lại y nguyên thì không ghi thêm
        call(HttpMethod.PUT, att, teacher.accessToken(), Map.of("marks", List.of(Map.of("userId", s.id(), "status", "PRESENT", "note", "Đến sớm"))))
                .andExpect(status().isOk());
        call(HttpMethod.GET, att + "/history", teacher.accessToken(), null).andExpect(jsonPath("$", hasSize(1)));
        call(HttpMethod.PUT, att, teacher.accessToken(), Map.of("marks", List.of(Map.of("userId", s.id(), "status", "PRESENT", "note", "x".repeat(501)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void historyNamesActorsAndClosedClassBlocksRevoke() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        name(mgr, "Giáo vụ Lan");
        long course = course();
        long a = newClass(course);
        long b = newClass(course);
        var s = register(newEmail(), PASSWORD);
        enroll(s, course, Instant.now().minus(1, ChronoUnit.DAYS));
        call(HttpMethod.POST, "/api/admin/classes/" + a + "/members", mgr.accessToken(), Map.of("userId", s.id())).andExpect(status().isCreated());
        call(HttpMethod.POST, "/api/admin/classes/" + a + "/members/" + s.id() + "/transfer", mgr.accessToken(), Map.of("toClassId", b)).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/admin/classes/students/" + s.id() + "/history", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].joinedByName").value("Giáo vụ Lan")).andExpect(jsonPath("$[0].leftByName").value(nullValue()))
                .andExpect(jsonPath("$[1].joinedByName").value("Giáo vụ Lan")).andExpect(jsonPath("$[1].leftByName").value("Giáo vụ Lan"));

        // bản ghi cũ (không người thực hiện) vẫn đọc được
        jdbc.update("update class_members set joined_by = null, left_by = null where user_id = ?", s.id());
        call(HttpMethod.GET, "/api/admin/classes/students/" + s.id() + "/history", mgr.accessToken(), null)
                .andExpect(jsonPath("$[0].joinedByName").value(nullValue()));

        var assistant = withRole("ASSISTANT");
        String id = json.readTree(call(HttpMethod.POST, "/api/admin/classes/" + a + "/assistants", mgr.accessToken(), Map.of("userId", assistant.id()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
        call(HttpMethod.POST, "/api/admin/classes/" + a + "/close", mgr.accessToken(), null).andExpect(status().isOk());
        call(HttpMethod.DELETE, "/api/admin/classes/" + a + "/staff/" + id, mgr.accessToken(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("class_closed"));
    }
}
