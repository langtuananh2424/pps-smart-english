package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-224 (V82): lượt cũ (cả Nghe ép và đang dở) vẫn là lượt đầy đủ; bản cũ của app ghi lượt không biết hai cột mới vẫn chạy. */
class V82ForcedPartRetryMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load();
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    @Test
    void oldAttemptsAndOldWritersKeepCountingAsSubmitted() {
        flyway("81").migrate();
        long c = insert("courses", Map.of("slug", "v82-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Topic", "status", "PUBLISHED"));
        long b = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "status", "PUBLISHED", "playback_mode", "LOCKED"));
        long u = insert("users", Map.of("email", "v82-" + UUID.randomUUID() + "@x.vn", "username", "v82user", "password_hash", "x"));
        var at = Timestamp.valueOf("2026-01-01 00:00:00");
        insert("student_exercise_attempts", Map.of("user_id", u, "bank_id", b, "started_at", at, "submitted_at", at, "result_mode", "COUNT_ONLY"));
        insert("student_exercise_attempts", Map.of("user_id", u, "bank_id", b, "started_at", at, "result_mode", "COUNT_ONLY"));

        flyway("82").migrate();

        insert("student_exercise_attempts", Map.of("user_id", u, "bank_id", b, "started_at", at, "submitted_at", at)); // app bản cũ
        assertEquals(3, jdbc.queryForObject("select count(*) from student_exercise_attempts where completes_bank and not part_retry", Integer.class));
    }
}
