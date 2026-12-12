package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.support.TestPostgres;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** V74: chỉ thêm cột/bảng, dữ liệu cũ nguyên vẹn; khóa duy nhất theo bộ; ảnh chụp xóa theo lô. */
class V74ImportPackageMigrationTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private static void migrate(DataSource ds, String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private long bank(String slug) {
        long course = insert("courses", Map.of("slug", slug, "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", topic, "title", "V74", "mode", "PRACTICE"));
    }

    @Test
    void oldRowsSurviveAndKeysAreUniquePerBank() {
        migrate(dataSource, "73");
        long bank = bank("v74-a");
        long otherBank = bank("v74-b");
        long group = insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "title", "G"));
        long q = jdbc.queryForObject("insert into questions (bank_id, type, prompt) values (?, 'CHOICE_ONE', 'cũ') returning id", Long.class, bank);
        long user = insert("users", Map.of("email", "v74-old@example.test"));
        long batch = jdbc.queryForObject(
                "insert into import_batches (bank_id, user_id, source, question_count) values (?, ?, 'PASTE', 1) returning id", Long.class, bank, user);

        migrate(dataSource, "74");

        assertEquals("cũ", jdbc.queryForObject("select prompt from questions where id = ?", String.class, q));
        assertEquals(0, jdbc.queryForObject("select updated_count from import_batches where id = ?", Integer.class, batch));
        assertEquals(1, jdbc.queryForObject("select count(*) from questions where id = ? and external_key is null", Integer.class, q));
        assertEquals(1, jdbc.queryForObject("select count(*) from question_groups where id = ? and external_key is null and import_batch_id is null",
                Integer.class, group));

        jdbc.update("update questions set external_key = 'Q1' where id = ?", q);
        // nhiều dòng chưa có khóa cùng tồn tại, cùng khóa ở bộ khác được
        jdbc.update("insert into questions (bank_id, type, prompt) values (?, 'CHOICE_ONE', 'khác')", bank);
        jdbc.update("insert into questions (bank_id, type, prompt, external_key) values (?, 'CHOICE_ONE', 'bộ khác', 'Q1')", otherBank);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into questions (bank_id, type, prompt, external_key) values (?, 'CHOICE_ONE', 'trùng', 'Q1')", bank));
        jdbc.update("update question_groups set external_key = 'G1' where id = ?", group);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into question_groups (bank_id, sort_order, external_key) values (?, 1, 'G1')", bank));
    }

    @Test
    void jsonSourceAllowedAndSnapshotsCascadeWithBatch() {
        migrate(dataSource, "74");
        long bank = bank("v74-c");
        long user = insert("users", Map.of("email", "v74@example.test"));
        long batch = jdbc.queryForObject(
                "insert into import_batches (bank_id, user_id, source, question_count) values (?, ?, 'JSON', 1) returning id", Long.class, bank, user);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into import_batches (bank_id, user_id, source, question_count) values (?, ?, 'WORD', 1)", bank, user));

        jdbc.update("insert into import_batch_snapshots (batch_id, entity, entity_id, before) values (?, 'QUESTION', 7, cast(? as jsonb))", batch, "{\"a\":1}");
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into import_batch_snapshots (batch_id, entity, entity_id, before) values (?, 'QUESTION', 7, cast('{}' as jsonb))", batch));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into import_batch_snapshots (batch_id, entity, entity_id, before) values (?, 'OTHER', 8, cast('{}' as jsonb))", batch));
        jdbc.update("delete from import_batches where id = ?", batch);
        assertEquals(0, jdbc.queryForObject("select count(*) from import_batch_snapshots", Integer.class));
    }
}
