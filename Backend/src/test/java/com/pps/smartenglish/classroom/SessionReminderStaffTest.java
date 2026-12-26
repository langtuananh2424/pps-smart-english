package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.classroom.service.SessionReminderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import java.util.Map;

/** D-181: người dạy cũng nhận nhắc lịch, đúng một lần mỗi buổi. */
class SessionReminderStaffTest extends ClassTestBase {

    @Autowired SessionReminderService reminders;

    private int reminderCount(long userId) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'SESSION_REMINDER'", Integer.class, userId);
    }

    private void window() {
        jdbc.update("update class_settings set reminder_minutes = 5000 where id = 1");
    }

    /** Trả mốc mặc định: mốc 5000 phút để lại làm job nhắc của các context khác quét hàng trăm buổi của test khác. */
    @AfterEach
    void restoreWindow() {
        jdbc.update("update class_settings set reminder_minutes = 60 where id = 1");
    }

    @Test
    void teacherAndStudentEachGetOneReminder() throws Exception {
        window();
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var s = memberOf(cls, course);
        createGroup(teacher, cls, at(60), 60);
        reminders.sendDue();
        reminders.sendDue();
        assertEquals(1, reminderCount(teacher.id()));
        assertEquals(1, reminderCount(s.id()));
        String body = jdbc.queryForObject("select payload from notifications where user_id = ? and type = 'SESSION_REMINDER'", String.class, teacher.id());
        assertTrue(body.contains("Sắp đến giờ dạy") && body.contains(URL));
        assertTrue(body.contains("/giang-day/lich?lop=" + cls + "&ngay="));
        String stu = jdbc.queryForObject("select payload from notifications where user_id = ? and type = 'SESSION_REMINDER'", String.class, s.id());
        assertTrue(stu.contains("/lop-cua-toi/lich"));
    }

    @Test
    void cancelledSessionIsNotReminded() throws Exception {
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        memberOf(cls, course);
        long id = createGroup(teacher, cls, at(60), 60);
        call(HttpMethod.POST, "/api/classes/" + cls + "/sessions/" + id + "/cancel", teacher.accessToken(), Map.of());
        window(); // mở mốc sau khi hủy để job nền không kịp nhắc trước lúc hủy
        reminders.sendDue();
        assertEquals(0, reminderCount(teacher.id()));
    }

    @Test
    void tutoringRemindsAssistantWithStudentName() throws Exception {
        window();
        long course = course();
        long cls = newClass(course);
        var mgr = withRole("TRAINING_MANAGER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, assistant, "ASSISTANT");
        var s = memberOf(cls, course);
        name(s, "Học viên Mai");
        createTutoring(mgr, cls, s.id(), assistant.id(), at(60), 30);
        reminders.sendDue();
        assertEquals(1, reminderCount(assistant.id()));
        String body = jdbc.queryForObject("select payload from notifications where user_id = ? and type = 'SESSION_REMINDER'", String.class, assistant.id());
        assertTrue(body.contains("Học viên Mai"));
    }
}
