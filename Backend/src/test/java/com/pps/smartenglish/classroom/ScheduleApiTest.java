package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** D-180 (B3): lịch gộp của người dùng và của giáo vụ; cách ly giữa các lớp (NFR-SEC-05). */
class ScheduleApiTest extends ClassTestBase {

    @Test
    void personalScheduleShowsOnlyOwnClassesAndOwnTutoring() throws Exception {
        long c1 = course();
        long c2 = course();
        long a = newClass(c1);
        long b = newClass(c2);
        var mgr = withRole("TRAINING_MANAGER");
        var teacherA = withRole("TEACHER");
        var teacherB = withRole("TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(a, teacherA, "TEACHER");
        staffOf(a, assistant, "ASSISTANT");
        staffOf(b, teacherB, "TEACHER");
        var s1 = memberOf(a, c1);
        var s2 = memberOf(a, c1);
        long g1 = createGroup(teacherA, a, at(60 * 24), 60);
        long t2 = createTutoring(mgr, a, s2.id(), assistant.id(), at(60 * 48), 30);
        long t1 = createTutoring(mgr, a, s1.id(), assistant.id(), at(60 * 72), 30);
        long gb = createGroup(teacherB, b, at(60 * 30), 60);
        long far = createGroup(teacherA, a, at(60 * 24 * 20), 60);

        // giáo viên lớp A: mọi buổi của lớp A theo giờ, không có buổi lớp B
        call(HttpMethod.GET, "/api/me/schedule", teacherA.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains((int) g1, (int) t2, (int) t1)))
                .andExpect(jsonPath("$[0].className").exists()).andExpect(jsonPath("$[0].courseTitle").exists())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) gb)))).andExpect(jsonPath("$[*].id", not(hasItem((int) far))));
        call(HttpMethod.GET, "/api/me/schedule", teacherB.accessToken(), null).andExpect(jsonPath("$[*].id", contains((int) gb)));
        call(HttpMethod.GET, "/api/me/schedule", assistant.accessToken(), null).andExpect(jsonPath("$", hasSize(3)));
        // học viên: buổi nhóm và buổi kèm của chính mình
        call(HttpMethod.GET, "/api/me/schedule", s1.accessToken(), null).andExpect(jsonPath("$[*].id", contains((int) g1, (int) t1)));
        call(HttpMethod.GET, "/api/me/schedule", s2.accessToken(), null).andExpect(jsonPath("$[*].id", contains((int) g1, (int) t2)));
        call(HttpMethod.GET, "/api/me/schedule", register(newEmail(), PASSWORD).accessToken(), null).andExpect(jsonPath("$", hasSize(0)));

        // khoảng ngày tường minh lấy được buổi xa; quá 62 ngày thì 400
        LocalDate today = LocalDate.now(com.pps.smartenglish.classroom.service.ClassService.VN);
        call(HttpMethod.GET, "/api/me/schedule?from=" + today + "&to=" + today.plusDays(30), teacherA.accessToken(), null)
                .andExpect(jsonPath("$[*].id", hasItem((int) far)));
        call(HttpMethod.GET, "/api/me/schedule?from=" + today + "&to=" + today.plusDays(61), teacherA.accessToken(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/me/schedule?from=" + today + "&to=" + today.plusDays(62), teacherA.accessToken(), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.to").exists());
        call(HttpMethod.GET, "/api/me/schedule", null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void adminScheduleCoversOpenClassesWithFilters() throws Exception {
        long c1 = course();
        long c2 = course();
        long a = newClass(c1);
        long b = newClass(c2);
        long closed = newClass(c2);
        var mgr = withRole("TRAINING_MANAGER");
        var ta = withRole("TEACHER");
        var tb = withRole("TEACHER");
        var tc = withRole("TEACHER");
        staffOf(a, ta, "TEACHER");
        staffOf(b, tb, "TEACHER");
        staffOf(closed, tc, "TEACHER");
        long ga = createGroup(ta, a, at(60 * 26), 60);
        long gb = createGroup(tb, b, at(60 * 27), 60);
        long gc = createGroup(tc, closed, at(60 * 28), 60);
        call(HttpMethod.POST, "/api/admin/classes/" + closed + "/close", mgr.accessToken(), null).andExpect(status().isOk());

        call(HttpMethod.GET, "/api/admin/classes/schedule", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) ga))).andExpect(jsonPath("$[*].id", hasItem((int) gb)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) gc))));
        call(HttpMethod.GET, "/api/admin/classes/schedule?classId=" + a, mgr.accessToken(), null).andExpect(jsonPath("$[*].id", contains((int) ga)));
        call(HttpMethod.GET, "/api/admin/classes/schedule?courseId=" + c2, mgr.accessToken(), null).andExpect(jsonPath("$[*].id", contains((int) gb)));
        call(HttpMethod.GET, "/api/admin/classes/schedule", ta.accessToken(), null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/admin/classes/schedule?from=2026-01-01&to=2026-06-01", mgr.accessToken(), null).andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/admin/classes/schedule?classId=" + a, mgr.accessToken(), Map.of()).andExpect(status().isOk());
    }
}
