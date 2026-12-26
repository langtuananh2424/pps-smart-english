package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

/** Thông báo sau commit không được xin kết nối thứ hai trên luồng request (bể một kết nối). */
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.connection-timeout=2000"})
class SingleConnectionNotifyTest extends ClassTestBase {

    @Autowired DataSource dataSource;

    @Test
    void assigningStudentNotifiesWithOneConnection() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long course = course();
        long cls = newClass(course);
        var st = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', CURRENT_TIMESTAMP)",
                st.id(), course);

        // giữ 2 trên 3 kết nối, còn đúng một cho request
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            call(HttpMethod.POST, "/api/admin/classes/" + cls + "/members", mgr.accessToken(), Map.of("userId", st.id()))
                    .andExpect(status().isCreated());

            assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'CLASS_ASSIGNED'", st.id()));
        }
    }
}
