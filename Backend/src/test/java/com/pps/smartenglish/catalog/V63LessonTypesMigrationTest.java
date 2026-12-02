package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** #111, D-185, D-186: V63 đổi lessons.type sang 5 loại; toàn bộ migration chạy sạch trên PostgreSQL 17 trống. */
class V63LessonTypesMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private Flyway flyway(String target) {
        var cfg = Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg");
        return (target == null ? cfg : cfg.target(target)).load();
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long topic() {
        long c = insert("courses", Map.of("slug", "v63-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        return insert("topics", Map.of("level_id", lv, "title", "Topic", "status", "PUBLISHED"));
    }

    private String typeOf(long lesson) {
        return jdbc.queryForObject("select type from lessons where id = ?", String.class, lesson);
    }

    @Test
    void convertsOldLessonTypesAndRejectsThemAfterwards() {
        flyway("62").migrate();
        long t = topic();
        long connective = insert("lessons", Map.of("topic_id", t, "type", "CONNECTIVE_VIDEO", "title", "A"));
        long reflex = insert("lessons", Map.of("topic_id", t, "type", "REFLEX_VIDEO", "title", "B"));

        flyway("63").migrate();

        assertEquals("VOCABULARY", typeOf(connective));
        assertEquals("SKILLS", typeOf(reflex));
        for (String old : List.of("CONNECTIVE_VIDEO", "REFLEX_VIDEO", "OTHER")) {
            assertThrows(DataIntegrityViolationException.class,
                    () -> insert("lessons", Map.of("topic_id", t, "type", old, "title", "x")), old);
        }
        for (String ok : List.of("THEORY", "VOCABULARY", "GRAMMAR", "SKILLS", "REVIEW")) {
            insert("lessons", Map.of("topic_id", t, "type", ok, "title", ok));
        }
        // chỉ còn đúng một CHECK trên cột type (CHECK cũ của V3 đã bỏ)
        var checks = jdbc.queryForList("select cc.check_clause from information_schema.check_constraints cc "
                + "join information_schema.table_constraints tc on tc.constraint_name = cc.constraint_name "
                + "where tc.table_name = 'lessons' and cc.check_clause ilike '%(type)::text%'", String.class);
        assertEquals(1, checks.size(), checks.toString());
    }

    @Test
    void allMigrationsRunCleanOnEmptyPostgresAndGrantLearnAccess() {
        var result = flyway(null).migrate();
        assertTrue(result.success);
        assertEquals(0, flyway(null).info().pending().length);
        assertEquals("64", flyway(null).info().current().getVersion().getVersion());
        List<String> roles = jdbc.queryForList("select r.code from role_permissions rp join roles r on r.id = rp.role_id "
                + "join permissions p on p.id = rp.permission_id where p.code = 'learn.access' order by r.code", String.class);
        assertEquals(List.of("ADMIN", "STUDENT"), roles);
        // chạy lại không làm gì (idempotent với Flyway)
        assertEquals(0, flyway(null).migrate().migrationsExecuted);
    }
}
