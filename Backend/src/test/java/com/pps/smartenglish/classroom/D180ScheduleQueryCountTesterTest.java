package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.classroom.service.ClassService;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

/** Tester D-180 (checklist P0/P2 N+1, dữ liệu lớn): số câu SQL của lịch gộp không tăng theo số lớp/buổi; khoảng 62 ngày tối đa vẫn nhanh. */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class D180ScheduleQueryCountTesterTest extends ClassTestBase {

    @Autowired EntityManagerFactory emf;

    private long[] measure(int classes, int perClass, boolean admin) throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        long course = course();
        for (int c = 0; c < classes; c++) {
            long cls = newClass(course);
            staffOf(cls, teacher, "TEACHER");
            var s = memberOf(cls, course());
            for (int i = 0; i < perClass; i++) {
                var start = at(60L * (c * perClass + i) + 60);
                long id = insert("class_sessions", Map.of("class_id", cls, "kind", "GROUP", "mode", "OFFLINE", "starts_at", Timestamp.from(start),
                        "ends_at", Timestamp.from(start.plusSeconds(1800)), "taught_by", teacher.id(), "created_by", teacher.id()));
                if (i % 2 == 0) {
                    insert("class_sessions", Map.of("class_id", cls, "kind", "TUTORING", "student_id", s.id(), "mode", "OFFLINE",
                            "starts_at", Timestamp.from(start.plusSeconds(1800)), "ends_at", Timestamp.from(start.plusSeconds(3000)),
                            "taught_by", teacher.id(), "created_by", teacher.id()));
                }
                assertTrue(id > 0);
            }
        }
        LocalDate today = LocalDate.now(ClassService.VN);
        String url = (admin ? "/api/admin/classes/schedule?courseId=" + course + "&" : "/api/me/schedule?") + "from=" + today + "&to=" + today.plusDays(29);
        var who = admin ? mgr : teacher;
        call(HttpMethod.GET, url, who.accessToken(), null).andExpect(status().isOk());
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        long t0 = System.nanoTime();
        var body = body(call(HttpMethod.GET, url, who.accessToken(), null).andExpect(status().isOk()));
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertEquals(classes * (perClass + (perClass + 1) / 2), body.size());
        return new long[] {stats.getPrepareStatementCount(), ms};
    }

    @Test
    void personalAndAdminScheduleDoNotIssueQueriesPerClassOrSession() throws Exception {
        for (boolean admin : new boolean[] {false, true}) {
            long[] small = measure(2, 2, admin);
            long[] big = measure(15, 20, admin);
            System.out.printf("[tester] schedule admin=%s: 2x2 -> %d SQL %d ms; 15x20 -> %d SQL %d ms%n", admin, small[0], small[1], big[0], big[1]);
            assertTrue(big[0] <= small[0] + 2, "N+1: " + small[0] + " -> " + big[0]);
            assertTrue(big[1] < 3000, "450 buổi mất " + big[1] + " ms");
        }
    }
}
