package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.support.TestPostgres;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-187 (V65): nới CHECK purpose trên DB đã có bộ COURSE, PLACEMENT, EXTRA và lượt làm cũ; không mất dữ liệu, cột mới null. */
class V65PracticeSetMigrationTest {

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
    void existingBanksAndAttemptsSurviveAndCheckAcceptsOnlyTopiclessPracticeSets() {
        flyway("64").migrate();
        long c = insert("courses", Map.of("slug", "v65-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Topic", "status", "PUBLISHED"));
        long course = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "status", "PUBLISHED"));
        insert("question_banks", Map.of("title", "Đầu vào", "mode", "EXAM", "purpose", "PLACEMENT", "time_limit_sec", 600));
        long u = insert("users", Map.of("email", "v65-" + UUID.randomUUID() + "@x.vn", "password_hash", "x"));
        long attempt = insert("student_exercise_attempts", Map.of("user_id", u, "bank_id", course, "started_at", java.sql.Timestamp.valueOf("2026-01-01 00:00:00")));
        int banksBefore = jdbc.queryForObject("select count(*) from question_banks", Integer.class);

        flyway("65").migrate();

        assertEquals(banksBefore, jdbc.queryForObject("select count(*) from question_banks", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from question_banks where description is not null or skill is not null "
                + "or level is not null or thumbnail_asset_id is not null", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from student_exercise_attempts where id = ? and course_id is not null", Integer.class, attempt));
        long set = insert("question_banks", Map.of("title", "Đề", "purpose", "PRACTICE_SET", "skill", "GRAMMAR"));
        jdbc.update("insert into practice_set_courses (bank_id, course_id) values (?, ?)", set, c);
        assertThrows(DataIntegrityViolationException.class,
                () -> insert("question_banks", Map.of("topic_id", t, "title", "Sai", "purpose", "PRACTICE_SET")));
        jdbc.update("delete from question_banks where id = ?", set); // ON DELETE CASCADE
        assertEquals(0, jdbc.queryForObject("select count(*) from practice_set_courses where bank_id = ?", Integer.class, set));
    }
}
