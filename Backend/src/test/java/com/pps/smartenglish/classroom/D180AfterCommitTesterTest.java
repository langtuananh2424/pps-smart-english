package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** Tester D-180 (vòng sửa): thông báo gửi sau commit (rollback thì không gửi, không gửi trùng); buổi nhóm chặn trùng kèm 1-1; className không lộ lớp khác. */
class D180AfterCommitTesterTest extends ClassTestBase {

    private int notes(long userId, String type) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = ?", Integer.class, userId, type);
    }

    @Test
    void rejectedChangeSendsNothingAndAcceptedChangeSendsOnce() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, assistant, "ASSISTANT");
        var st = memberOf(cls, course);
        Instant g = at(5000);
        createGroup(teacher, cls, g, 60);
        long tut = createTutoring(mgr, cls, st.id(), assistant.id(), at(5300), 60);
        String p = "/api/classes/" + cls + "/sessions/" + tut;
        int before = notes(st.id(), "SESSION_CHANGED");
        call(HttpMethod.PATCH, p, mgr.accessToken(), Map.of("startsAt", g.toString(), "endsAt", g.plus(60, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isConflict());
        assertEquals(before, notes(st.id(), "SESSION_CHANGED"), "409 rollback mà vẫn gửi thông báo");
        Instant moved = at(5600);
        call(HttpMethod.PATCH, p, mgr.accessToken(), Map.of("startsAt", moved.toString(), "endsAt", moved.plus(60, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isOk());
        assertEquals(before + 1, notes(st.id(), "SESSION_CHANGED"));
        call(HttpMethod.POST, p + "/cancel", mgr.accessToken(), null).andExpect(status().isOk());
        assertEquals(before + 2, notes(st.id(), "SESSION_CHANGED"));
        // xếp lớp: lớp đầy (409) không thông báo, xếp được thì đúng một
        var s2 = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP)", s2.id(), course);
        jdbc.update("update classes set capacity = 1 where id = ?", cls);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", s2.id())).andExpect(status().isConflict());
        assertEquals(0, notes(s2.id(), "CLASS_ASSIGNED"));
        jdbc.update("update classes set capacity = 20 where id = ?", cls);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", s2.id())).andExpect(status().isCreated());
        assertEquals(1, notes(s2.id(), "CLASS_ASSIGNED"));
    }

    @Test
    void groupSessionBlockedByStudentsTutoringAndOutsiderSeesNoClassName() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long a = newClass(course);
        long b = newClass(course);
        var tA = withRole("TEACHER");
        staffOf(a, tA, "TEACHER");
        var asA = withRole("ASSISTANT");
        staffOf(a, asA, "ASSISTANT");
        var tB = withRole("TEACHER");
        staffOf(b, tB, "TEACHER");
        staffOf(b, asA, "ASSISTANT"); // trợ giảng dạy cả hai lớp
        var st = memberOf(a, course);
        Instant t = at(7000);
        long tut = createTutoring(mgr, a, st.id(), asA.id(), t, 60);
        postGroup(tA, a, group(t.plus(30, ChronoUnit.MINUTES), 60)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.conflictSessionId").value(tut));
        postGroup(tA, a, group(t.plus(60, ChronoUnit.MINUTES), 60)).andExpect(status().isCreated());
        // giáo viên lớp B xếp buổi cho trợ giảng chung: trùng buổi kèm lớp A nhưng không thấy tên lớp A
        var body = group(t, 60);
        body.put("taughtBy", asA.id());
        postGroup(tB, b, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.className").value(Matchers.nullValue()));
        call(HttpMethod.POST, "/api/classes/" + b + "/sessions", mgr.accessToken(), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.className").isString());
    }
}
