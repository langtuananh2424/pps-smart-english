package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** D-180 (B6, B8, B9): chặn trùng giờ, nhãn "đã đổi", ghi chú buổi. */
class SessionOverlapTest extends ClassTestBase {

    @Test
    void teacherCannotDoubleBookAcrossClassesButTouchingAndCancelledAreFine() throws Exception {
        long course = course();
        long a = newClass(course);
        long b = newClass(course());
        var teacher = withRole("TEACHER");
        staffOf(a, teacher, "TEACHER");
        staffOf(b, teacher, "TEACHER");
        Instant t = at(600);
        long first = createGroup(teacher, a, t, 90);

        postGroup(teacher, b, group(t.plusSeconds(30 * 60), 60)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("session_overlap"))
                .andExpect(jsonPath("$.error.details.conflictSessionId").value(first))
                .andExpect(jsonPath("$.error.details.className").exists())
                .andExpect(jsonPath("$.error.details.startsAt").value(t.toString()));

        // chạm ranh (kết thúc = bắt đầu) không trùng
        long touching = createGroup(teacher, b, t.plusSeconds(90 * 60), 60);
        assertTrue(touching > 0);

        // buổi hủy không tính
        call(HttpMethod.POST, "/api/classes/" + a + "/sessions/" + first + "/cancel", teacher.accessToken(), null).andExpect(status().isOk());
        createGroup(teacher, b, t, 30);
    }

    @Test
    void concurrentOverlappingCreatesLetExactlyOneWin() throws Exception {
        long a = newClass(course());
        long b = newClass(course());
        var teacher = withRole("TEACHER");
        staffOf(a, teacher, "TEACHER");
        staffOf(b, teacher, "TEACHER");
        Instant t = at(2000);
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var futures = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (long cls : new long[] {a, b}) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return postGroup(teacher, cls, group(t, 60)).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            var codes = new java.util.ArrayList<Integer>();
            for (var f : futures) {
                codes.add(f.get(60, java.util.concurrent.TimeUnit.SECONDS));
            }
            java.util.Collections.sort(codes);
            assertEquals(java.util.List.of(201, 409), codes);
            assertEquals(1, count("select count(*) from class_sessions where taught_by = ?", teacher.id()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void groupSessionAlsoRejectsMemberTutoringAndHidesForeignClassName() throws Exception {
        long course = course();
        long cls = newClass(course);
        long other = newClass(course());
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        var outsider = withRole("TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, teacher, "TEACHER");
        staffOf(cls, assistant, "ASSISTANT");
        var s = memberOf(cls, course);
        Instant t = at(2500);
        long tut = createTutoring(mgr, cls, s.id(), assistant.id(), t, 60);

        // buổi nhóm trùng buổi kèm của một học viên trong lớp
        postGroup(teacher, cls, group(t.plusSeconds(600), 30)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.conflictSessionId").value(tut)).andExpect(jsonPath("$.error.details.className").exists());
        createGroup(teacher, cls, t.plusSeconds(3600), 30); // chạm ranh thì được
        // đổi giờ buổi nhóm sang giờ trùng buổi kèm cũng bị chặn
        long g = createGroup(teacher, cls, t.plusSeconds(3 * 3600), 30);
        call(HttpMethod.PATCH, "/api/classes/" + cls + "/sessions/" + g, teacher.accessToken(),
                Map.of("startsAt", t.plusSeconds(300).toString(), "endsAt", t.plusSeconds(1800).toString())).andExpect(status().isConflict());

        // người gọi không phụ trách lớp chứa buổi trùng: không thấy tên lớp, vẫn thấy giờ
        staffOf(cls, outsider, "ASSISTANT");
        staffOf(other, outsider, "TEACHER");
        var caller = withRole("TEACHER");
        staffOf(other, caller, "TEACHER");
        Instant u = at(2800);
        createGroup(outsider, cls, u, 60);
        var body = group(u.plusSeconds(600), 30);
        body.put("taughtBy", outsider.id());
        postGroup(caller, other, body).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.className").doesNotExist())
                .andExpect(jsonPath("$.error.details.startsAt").value(u.toString()));
    }

    @Test
    void weeklyRepeatRejectsWholeBatchAndNamesFirstConflict() throws Exception {
        long a = newClass(course());
        long b = newClass(course());
        var teacher = withRole("TEACHER");
        staffOf(a, teacher, "TEACHER");
        staffOf(b, teacher, "TEACHER");
        Instant t = at(24 * 60);
        long existing = createGroup(teacher, b, t.plusSeconds(7 * 24 * 3600), 60); // trùng buổi lặp thứ hai
        long existing2 = createGroup(teacher, b, t.plusSeconds(14 * 24 * 3600), 60);

        var body = group(t, 60);
        body.put("repeatUntil", java.time.LocalDate.now(com.pps.smartenglish.classroom.service.ClassService.VN).plusDays(16).toString());
        postGroup(teacher, a, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.conflictSessionId").value(existing));
        assertEquals(0, count("select count(*) from class_sessions where class_id = ?", a));
        assertTrue(existing2 > existing);
    }

    @Test
    void tutoringRespectsAssistantAndStudentSchedules() throws Exception {
        long course = course();
        long cls = newClass(course);
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        var as1 = withRole("ASSISTANT");
        var as2 = withRole("ASSISTANT");
        staffOf(cls, teacher, "TEACHER");
        staffOf(cls, as1, "ASSISTANT");
        staffOf(cls, as2, "ASSISTANT");
        var s = memberOf(cls, course);
        Instant t = at(900);
        createGroup(teacher, cls, t, 90);
        String url = "/api/admin/classes/" + cls + "/tutoring";

        // học viên đang có buổi nhóm lúc này dù trợ giảng rảnh
        call(HttpMethod.POST, url, mgr.accessToken(), tutoring(s.id(), as1.id(), t.plusSeconds(30 * 60), 30))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("session_overlap"));
        long ok = createTutoring(mgr, cls, s.id(), as1.id(), t.plusSeconds(90 * 60), 30);

        // trợ giảng đã bận
        call(HttpMethod.POST, url, mgr.accessToken(), tutoring(memberOf(cls, course).id(), as1.id(), t.plusSeconds(100 * 60), 30))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.conflictSessionId").value(ok));
        // học viên đã có buổi kèm khác
        call(HttpMethod.POST, url, mgr.accessToken(), tutoring(s.id(), as2.id(), t.plusSeconds(100 * 60), 30))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.conflictSessionId").value(ok));
    }

    @Test
    void editingExcludesItselfAndMarksChanged() throws Exception {
        long cls = newClass(course());
        long other = newClass(course());
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        staffOf(other, teacher, "TEACHER");
        Instant t = at(1200);
        long id = createGroup(teacher, cls, t, 60);
        createGroup(teacher, other, t.plusSeconds(3 * 3600), 60);
        String url = "/api/classes/" + cls + "/sessions/" + id;

        call(HttpMethod.GET, "/api/classes/" + cls + "/sessions", teacher.accessToken(), null).andExpect(jsonPath("$[0].changed").value(false));

        // ghi chú không làm buổi thành "đã đổi"
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("note", "Mang sách")).andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("Mang sách")).andExpect(jsonPath("$.changed").value(false))
                .andExpect(jsonPath("$.previousStartsAt").doesNotExist());

        // dời 30 phút (chồng lên giờ cũ của chính nó): hợp lệ, lưu giờ trước đó
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("startsAt", t.plusSeconds(1800).toString(), "endsAt", t.plusSeconds(5400).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.changed").value(true))
                .andExpect(jsonPath("$.previousStartsAt").value(t.toString())).andExpect(jsonPath("$.previousEndsAt").value(t.plusSeconds(3600).toString()))
                .andExpect(jsonPath("$.note").value("Mang sách"));

        // dời sang giờ trùng buổi của lớp khác
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("startsAt", t.plusSeconds(3 * 3600).toString(), "endsAt", t.plusSeconds(4 * 3600).toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("session_overlap"));

        // ghi chú rỗng xóa ghi chú
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("note", "")).andExpect(status().isOk()).andExpect(jsonPath("$.note").doesNotExist());
    }

    @Test
    void linkChangeMarksChangedAndNoteTooLongIsRejected() throws Exception {
        long cls = newClass(course());
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        long id = createGroup(teacher, cls, at(1500), 60);
        String url = "/api/classes/" + cls + "/sessions/" + id;
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("meetingUrl", "https://zoom.us/j/123")).andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(true)).andExpect(jsonPath("$.previousStartsAt").doesNotExist());
        call(HttpMethod.PATCH, url, teacher.accessToken(), Map.of("note", "x".repeat(501))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.note").exists());
        var withNote = group(at(1700), 60);
        withNote.put("note", "Học bài 3");
        postGroup(teacher, cls, withNote).andExpect(status().isCreated()).andExpect(jsonPath("$[0].note").value("Học bài 3"));
    }
}
