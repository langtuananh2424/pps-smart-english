package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.pps.smartenglish.classroom.service.SessionReminderService;
import com.pps.smartenglish.retention.service.NotificationService;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** D-181: một buổi lỗi khi nhắc thì hoàn tác riêng buổi đó, buổi khác vẫn được nhắc; buổi lỗi được thử lại ở lần sau. */
class SessionReminderIsolationTest extends ClassTestBase {

    @Autowired SessionReminderService reminders;
    @MockitoSpyBean NotificationService notifications;

    @AfterEach
    void restore() {
        Mockito.reset(notifications);
        jdbc.update("update class_settings set reminder_minutes = 60 where id = 1");
    }

    private int count(long userId) {
        return count("select count(*) from notifications where user_id = ? and type = 'SESSION_REMINDER'", userId);
    }

    @Test
    void failingSessionDoesNotRollBackOthers() throws Exception {
        jdbc.update("update class_settings set reminder_minutes = 300 where id = 1");
        long course = course();
        long bad = newClass(course);
        long good = newClass(course);
        var t1 = withRole("TEACHER");
        var t2 = withRole("TEACHER");
        staffOf(bad, t1, "TEACHER");
        staffOf(good, t2, "TEACHER");
        long badSession = createGroup(t1, bad, at(60), 60);
        createGroup(t2, good, at(70), 60);
        doThrow(new IllegalStateException("boom")).when(notifications)
                .sessionReminderStaff(eq(Set.of(t1.id())), anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyString());

        reminders.sendDue();
        assertEquals(1, count(t2.id()), "buổi khác vẫn được nhắc");
        assertEquals(0, count(t1.id()));
        assertEquals(null, jdbc.queryForObject("select reminded_at from class_sessions where id = ?", java.sql.Timestamp.class, badSession),
                "claim của buổi lỗi bị hoàn tác để thử lại");

        Mockito.reset(notifications);
        reminders.sendDue();
        assertEquals(1, count(t1.id()));
    }
}
