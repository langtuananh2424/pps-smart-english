package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.SessionReminderService;
import java.sql.Timestamp;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester D-181 (FR-SES-03): nhắc người dạy khi đổi giờ, buổi đã qua, chạy đồng thời, khóa users trong transaction nhắc. */
class SessionReminderTesterTest extends ClassTestBase {

    @Autowired SessionReminderService reminders;
    @Autowired TransactionTemplate tx;

    private int reminders(long userId) {
        return count("select count(*) from notifications where user_id = ? and type = 'SESSION_REMINDER'", userId);
    }

    private void window(int minutes) {
        jdbc.update("update class_settings set reminder_minutes = ? where id = 1", minutes);
    }

    @AfterEach
    void restoreWindow() {
        window(60);
    }

    @Test
    void rescheduleRemindsTeacherAgainWithNewDayInLink() throws Exception {
        window(300);
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var s = memberOf(cls, course);
        long id = createGroup(teacher, cls, at(60), 60);
        reminders.sendDue();
        assertEquals(1, reminders(teacher.id()));

        call(HttpMethod.PATCH, "/api/classes/" + cls + "/sessions/" + id, teacher.accessToken(),
                Map.of("startsAt", at(180).toString(), "endsAt", at(240).toString())).andExpect(status().isOk());
        reminders.sendDue();
        reminders.sendDue();
        assertEquals(2, reminders(teacher.id()), "đổi giờ thì người dạy được nhắc lại đúng một lần");
        assertEquals(2, reminders(s.id()));
    }

    @Test
    void sessionAlreadyStartedIsNotReminded() throws Exception {
        window(300);
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var start = at(-5);
        insert("class_sessions", Map.of("class_id", cls, "kind", "GROUP", "mode", "OFFLINE", "starts_at", Timestamp.from(start),
                "ends_at", Timestamp.from(start.plusSeconds(3600)), "taught_by", teacher.id(), "created_by", teacher.id()));
        reminders.sendDue();
        assertEquals(0, reminders(teacher.id()));
    }

    /** Hai instance chạy job cùng lúc: mỗi người chỉ một thông báo mỗi buổi. */
    @Test
    void concurrentJobRunsRemindEachPersonOnce() throws Exception {
        window(300);
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        var s = memberOf(cls, course);
        for (int i = 0; i < 4; i++) {
            createGroup(teacher, cls, at(60 + 61L * i), 60);
        }
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        try {
            var a = pool.submit(() -> { go.await(); return reminders.sendDue(); });
            var b = pool.submit(() -> { go.await(); return reminders.sendDue(); });
            go.countDown();
            a.get(30, TimeUnit.SECONDS);
            b.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(4, reminders(teacher.id()));
        assertEquals(4, reminders(s.id()));
    }

    /**
     * D-181 (cập nhật): người dạy ghi ở buổi đã bị thu hồi phân công thì không được nhắc; giáo viên chính đang phụ trách
     * được nhắc thay. Giáo viên chính trùng người dạy thì chỉ một thông báo.
     */
    @Test
    void revokedAssistantIsNotRemindedMainTeacherIsInstead() throws Exception {
        window(300);
        long course = course();
        long cls = newClass(course);
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        var assistant = withRole("ASSISTANT");
        staffOf(cls, teacher, "TEACHER");
        staffOf(cls, assistant, "ASSISTANT");
        var s = memberOf(cls, course);
        long session = createTutoring(mgr, cls, s.id(), assistant.id(), at(60), 30);
        long assignment = jdbc.queryForObject("select id from class_staff where class_id = ? and user_id = ?", Long.class, cls, assistant.id());
        call(HttpMethod.DELETE, "/api/admin/classes/" + cls + "/staff/" + assignment, mgr.accessToken(), null).andExpect(status().isOk());

        reminders.sendDue();
        assertEquals("SCHEDULED", jdbc.queryForObject("select status from class_sessions where id = ?", String.class, session));
        assertEquals(0, reminders(assistant.id()), "phân công đã thu hồi thì không nhắc");
        assertEquals(1, reminders(teacher.id()), "giáo viên chính đang phụ trách được nhắc thay");
        assertEquals(1, reminders(s.id()));
    }

    /**
     * PostgreSQL: ghi thông báo (FK tới users) trong transaction nhắc chỉ giữ khóa KEY SHARE, không được chặn khóa
     * FOR NO KEY UPDATE mà kiểm trùng giờ (SessionOverlapGuard) lấy trên cùng người dạy.
     */
    @Test
    void reminderTransactionDoesNotBlockOverlapLockOnTeacher() throws Exception {
        assumeFalse(isH2(), "H2 không có FOR NO KEY UPDATE");
        window(300);
        long course = course();
        long cls = newClass(course);
        var teacher = withRole("TEACHER");
        staffOf(cls, teacher, "TEACHER");
        createGroup(teacher, cls, at(60), 60);
        var pool = Executors.newSingleThreadExecutor();
        try {
            tx.executeWithoutResult(st -> {
                reminders.sendDue();
                assertEquals(1, reminders(teacher.id()));
                var other = pool.submit(() -> new TransactionTemplate(tx.getTransactionManager()).execute(t2 -> {
                    jdbc.execute("set local lock_timeout = '3s'");
                    return jdbc.queryForList("select id from users where id = ? for no key update", Long.class, teacher.id()).size();
                }));
                try {
                    assertEquals(1, other.get(10, TimeUnit.SECONDS));
                } catch (Exception e) {
                    throw new AssertionError("khóa users của kiểm trùng giờ bị transaction nhắc chặn: " + e, e);
                }
            });
        } finally {
            pool.shutdownNow();
        }
        assertTrue(reminders(teacher.id()) == 1);
    }
}
