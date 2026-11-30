package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/**
 * Tester D-180 (checklist P0 khóa/treo): đổi giờ buổi kèm 1-1 khóa dòng users của trợ giảng và học viên (FOR UPDATE) rồi
 * gửi thông báo cho học viên trong transaction REQUIRES_NEW; insert notifications có FK tới users cần FOR KEY SHARE nên chờ
 * chính transaction ngoài: treo vĩnh viễn trên PostgreSQL. H2 không tái hiện được, chạy test với PostgreSQL 17.
 */
class D180TutoringRescheduleLockTesterTest extends ClassTestBase {

    @Test
    void reschedulingTutoringDoesNotHang() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = newClass(course);
        var assistant = withRole("ASSISTANT");
        staffOf(cls, assistant, "ASSISTANT");
        var student = memberOf(cls, course);
        Instant start = at(4000);
        long tut = createTutoring(mgr, cls, student.id(), assistant.id(), start, 60);
        Instant moved = start.plus(1, ChronoUnit.DAYS);
        assertTimeoutPreemptively(Duration.ofSeconds(15), () -> call(HttpMethod.PATCH, "/api/classes/" + cls + "/sessions/" + tut, mgr.accessToken(),
                Map.of("startsAt", moved.toString(), "endsAt", moved.plus(60, ChronoUnit.MINUTES).toString())).andExpect(status().isOk()),
                "PATCH đổi giờ buổi kèm 1-1 treo (khóa users FOR UPDATE + thông báo REQUIRES_NEW)");
        // hủy buổi kèm (không khóa users) vẫn chạy
        assertTimeoutPreemptively(Duration.ofSeconds(15), () -> call(HttpMethod.POST, "/api/classes/" + cls + "/sessions/" + tut + "/cancel",
                mgr.accessToken(), null).andExpect(status().isOk()));
    }
}
