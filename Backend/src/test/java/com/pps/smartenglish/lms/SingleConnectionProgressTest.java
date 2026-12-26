package com.pps.smartenglish.lms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.context.TestPropertySource;

/** Bể một kết nối: request nào giữ kết nối mà xin thêm (REQUIRES_NEW, việc sau commit) sẽ tự khóa và lỗi. */
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.connection-timeout=2000"})
class SingleConnectionProgressTest extends ApiTestBase {

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    @Autowired DataSource dataSource;

    @Test
    void finishingLessonNeedsOnlyOneConnectionAndStillGrantsXp() throws Exception {
        long course = insert("courses", Map.of("slug", "pool-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long lesson = insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "B", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "dQw4w9WgXcQ", "duration_sec", 20));
        var user = register(newEmail(), "Password123!");

        // giữ 2 trên 3 kết nối: phần còn lại của test chỉ còn đúng một (Flyway lúc khởi động cần 2 nên không đặt bể = 1)
        try (var a = dataSource.getConnection(); var b = dataSource.getConnection()) {
            send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/lessons/" + lesson + "/progress").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("positionSec", 20, "watchedDeltaSec", 20))), user.accessToken())
                    .andExpect(status().isOk()).andExpect(jsonPath("$.completed").value(true));

            send(get("/api/me/xp/lessons/" + lesson), user.accessToken()).andExpect(jsonPath("$.xp").value(10));
            assertEquals(1, count("select count(*) from activity_days where user_id = ?", user.id()));
        }
    }
}
