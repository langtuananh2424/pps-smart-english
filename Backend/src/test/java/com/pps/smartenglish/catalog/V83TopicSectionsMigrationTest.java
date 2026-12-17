package com.pps.smartenglish.catalog;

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

/** D-226 (V83): dữ liệu cũ giữ nguyên; bản cũ của app (không biết cột mới) vẫn ghi và xóa được khi deploy rolling. */
class V83TopicSectionsMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load();
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private long lesson(long topic, int order) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài " + order, "status", "PUBLISHED", "sort_order", order));
    }

    @Test
    void oldRowsStayUnsectionedAndTheOldAppKeepsWriting() {
        flyway("82").migrate();
        long c = insert("courses", Map.of("slug", "v83-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit", "status", "PUBLISHED"));
        long l1 = lesson(t, 4);
        long b1 = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "status", "PUBLISHED"));

        flyway("83").migrate();

        assertEquals(1, count("select count(*) from lessons where id = ? and sort_order = 4 and section_id is null", l1));
        assertEquals(1, count("select count(*) from question_banks where id = ? and sort_order = 0 and section_id is null", b1));
        assertEquals(0, count("select layout_version from topics where id = ?", t));

        // app bản cũ: thêm, sửa không nhắc tới cột mới
        long l2 = lesson(t, 5);
        long b2 = insert("question_banks", Map.of("topic_id", t, "title", "Bộ mới", "status", "DRAFT"));
        long s = insert("topic_sections", Map.of("topic_id", t, "title", "Phần", "skill", "LISTENING"));
        jdbc.update("update lessons set section_id = ? where id = ?", s, l2);
        jdbc.update("update question_banks set section_id = ? where id = ?", s, b2);
        jdbc.update("update lessons set title = 'Đổi', sort_order = 9 where id = ?", l2);
        assertEquals(1, count("select count(*) from lessons where id = ? and section_id = ?", l2, s));

        // xóa mục như bản cũ không vướng phần; kỹ năng ngoài danh sách bị chặn; xóa phần thì mục còn nguyên
        assertEquals(1, jdbc.update("delete from question_banks where id = ?", b2));
        assertThrows(DataIntegrityViolationException.class, () -> insert("topic_sections", Map.of("topic_id", t, "title", "X", "skill", "MATH")));
        jdbc.update("delete from topic_sections where id = ?", s);
        assertEquals(1, count("select count(*) from lessons where id = ? and section_id is null", l2));
    }
}
