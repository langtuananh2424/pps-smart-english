package com.pps.smartenglish.classroom;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** D-246: cài đặt cho xếp lại học viên đã học xong; một luật chung cho xếp lẻ, xếp hàng loạt và danh sách chờ. */
class ClassReassignCompletedTest extends ClassTestBase {

    private static final String SETTINGS = "/api/admin/classes/settings";

    @AfterEach
    void reset() {
        jdbc.update("update class_settings set allow_reassign_completed = false where id = 1");
    }

    private Account student(long courseId) throws Exception {
        var s = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP, null)",
                s.id(), courseId);
        return s;
    }

    /** Học viên đã học xong một lớp của khóa. */
    private Account graduate(long courseId, long oldClass) throws Exception {
        var s = student(courseId);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at, left_at) values (?, ?, ?, 'COMPLETED', null, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                oldClass, courseId, s.id());
        return s;
    }

    private void toggle(Account mgr, boolean on) throws Exception {
        call(HttpMethod.PUT, SETTINGS, mgr.accessToken(), Map.of("reminderMinutes", 60, "allowReassignCompleted", on)).andExpect(status().isOk());
    }

    private String waitingUrl(long course) {
        return "/api/admin/classes/waiting?courseId=" + course;
    }

    @Test
    void settingDefaultsOffTogglesAndAudits() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        call(HttpMethod.GET, SETTINGS, mgr.accessToken(), null).andExpect(status().isOk()).andExpect(jsonPath("$.allowReassignCompleted").value(false));
        long before = count("select count(*) from audit_logs where action = 'CLASS_SETTINGS_UPDATE'");
        toggle(mgr, true);
        call(HttpMethod.GET, SETTINGS, mgr.accessToken(), null).andExpect(jsonPath("$.allowReassignCompleted").value(true));
        assertEquals(before + 1, count("select count(*) from audit_logs where action = 'CLASS_SETTINGS_UPDATE'"));
        // payload cũ không có trường: giữ giá trị đang bật
        call(HttpMethod.PUT, SETTINGS, mgr.accessToken(), Map.of("reminderMinutes", 90)).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowReassignCompleted").value(true)).andExpect(jsonPath("$.reminderMinutes").value(90));
        toggle(mgr, false);
        call(HttpMethod.GET, SETTINGS, mgr.accessToken(), null).andExpect(jsonPath("$.allowReassignCompleted").value(false));
        jdbc.update("update class_settings set reminder_minutes = 60 where id = 1");
    }

    @Test
    void singleAssignRejectsDeletedAndCompletedWhenOff() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long oldCls = newClass(course);
        long cls = newClass(course);
        var done = graduate(course, oldCls);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", done.id()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_waiting"))
                .andExpect(jsonPath("$.error.message").value("Không còn trong danh sách chờ xếp lớp"));
        var gone = student(course);
        jdbc.update("update users set status = 'DELETED' where id = ?", gone.id());
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", gone.id()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("not_waiting"));
        assertEquals(0, count("select count(*) from class_members where class_id = ?", cls));
    }

    @Test
    void singleAssignAcceptsCompletedWhenOnAndKeepsHistory() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long oldCls = newClass(course);
        long cls = newClass(course);
        var done = graduate(course, oldCls);
        toggle(mgr, true);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", done.id()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertEquals(1, count("select count(*) from class_members where class_id = ? and user_id = ? and status = 'ACTIVE'", cls, done.id()));
        assertEquals(1, count("select count(*) from class_members where class_id = ? and user_id = ? and status = 'COMPLETED'", oldCls, done.id()));
        // đã có lớp đang học thì vẫn chặn kể cả khi bật
        call(HttpMethod.POST, "/api/admin/classes/" + newClass(course) + "/members", mgr.accessToken(), Map.of("userId", done.id()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("already_in_class"));
    }

    @Test
    void bulkFollowsTheToggle() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long oldCls = newClass(course);
        long cls = newClass(course);
        var done = graduate(course, oldCls);
        var fresh = student(course);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members/bulk", mgr.accessToken(), Map.of("userIds", List.of(done.id(), fresh.id())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("bulk_rejected"))
                .andExpect(jsonPath("$.error.details.rejected[0].reason").value("not_waiting"));
        toggle(mgr, true);
        call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members/bulk", mgr.accessToken(), Map.of("userIds", List.of(done.id(), fresh.id())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.assigned").value(2));
        assertEquals(2, count("select count(*) from class_members where class_id = ? and status = 'ACTIVE'", cls));
    }

    @Test
    void waitingListIncludesCompletedOnlyWhenOnWithClassName() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long oldCls = newClass(course);
        jdbc.update("update classes set name = 'Lớp cũ A' where id = ?", oldCls);
        var done = graduate(course, oldCls);
        var fresh = student(course);
        var active = memberOfEnrolled(course);
        var gone = graduate(course, oldCls);
        jdbc.update("update users set status = 'DELETED' where id = ?", gone.id());

        call(HttpMethod.GET, waitingUrl(course), mgr.accessToken(), null).andExpect(jsonPath("$.data[*].userId", not(hasItem((int) done.id()))))
                .andExpect(jsonPath("$.data[*].userId", hasItem((int) fresh.id())));
        toggle(mgr, true);
        call(HttpMethod.GET, waitingUrl(course), mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.userId == " + done.id() + ")].completedClassName").value(hasItem("Lớp cũ A")))
                .andExpect(jsonPath("$.data[?(@.userId == " + fresh.id() + ")].completedClassName").value(hasItem((String) null)))
                .andExpect(jsonPath("$.data[?(@.userId == " + active.id() + ")]", hasSize(0)))
                .andExpect(jsonPath("$.data[?(@.userId == " + gone.id() + ")]", hasSize(0)));
        // phân trang vẫn đúng: tổng 2 (done, fresh), mỗi trang 1
        call(HttpMethod.GET, waitingUrl(course) + "&limit=1&page=2", mgr.accessToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.data", hasSize(1)));
    }

    private Account memberOfEnrolled(long course) throws Exception {
        var s = student(course);
        long cls = newClass(course);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                cls, course, s.id(), course + ":" + s.id());
        return s;
    }
}
