package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.TestPostgres;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester PR 6 (D-202): V73 trên khoảng 10k câu nói kiểu cũ + 10k câu khác (checklist P0: dữ liệu lớn) chạy xong trong thời gian
 * chấp nhận được, chỉ đổi đúng các dòng cần đổi, payload/answer_version/câu trả lời giữ nguyên; ghi lại mức ràng buộc ở DB.
 */
class V73SpeakingLoadTesterTest {

    private static final int PER_TYPE = 2_000; // 5 kiểu cũ x 2.000 = 10.000 câu

    private static void migrate(DataSource ds, String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private static long insert(JdbcTemplate db, String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(db).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    @Test
    void tenThousandLegacySpeakingQuestionsMigrateQuicklyAndExactly() {
        DataSource ds = TestPostgres.freshDatabase();
        JdbcTemplate db = new JdbcTemplate(ds);
        migrate(ds, "72");
        long course = insert(db, "courses", Map.of("slug", "v73-load", "title", "Khóa", "status", "PUBLISHED"));
        long level = insert(db, "course_levels", Map.of("course_id", course, "code", "A", "title", "A", "status", "PUBLISHED"));
        long topic = insert(db, "topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        long bank = insert(db, "question_banks", Map.of("topic_id", topic, "title", "Load", "mode", "PRACTICE"));
        long user = insert(db, "users", Map.of("email", "v73-load@example.test"));
        long attempt = insert(db, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));

        db.update("""
                insert into questions (bank_id, type, prompt, payload, answer_version)
                select ?, 'LISTEN_RECORD', 'q' || g, jsonb_build_object('prompt', 'Repeat ' || g, 'maxSeconds', 30), 2
                from generate_series(1, ?) g
                """, bank, PER_TYPE);
        for (String t : new String[] {"VIDEO_SHORT", "VIDEO_CUE", "VIDEO_DISCUSS", "VIDEO_PICTURE"}) {
            db.update("""
                    insert into questions (bank_id, type, prompt, payload, answer_version)
                    select ?, ?, 'q' || g, jsonb_build_object('at', g, 'prompt', 'Say ' || g, 'cue', 'c'), 3
                    from generate_series(1, ?) g
                    """, bank, t, PER_TYPE);
        }
        // câu không liên quan: không được đụng tới
        db.update("""
                insert into questions (bank_id, type, prompt, payload, variant, answer_version)
                select ?, case when g % 2 = 0 then 'SPEAKING' else 'GAP_FILL' end, 'o' || g,
                       case when g % 2 = 0 then jsonb_build_object('part', 1, 'prompt', 'Hi') else jsonb_build_object('text', 'x') end,
                       case when g % 2 = 0 then null else 'DICTATION' end, 5
                from generate_series(1, 10000) g
                """, bank);
        db.update("""
                insert into student_answers (attempt_id, question_id, is_correct, credit, answer_version)
                select ?, id, null, 0.5, answer_version from questions where type like 'VIDEO_%'
                """, attempt);
        String before = db.queryForObject("select md5(string_agg(id || ':' || payload::text || ':' || answer_version, ',' order by id)) from questions",
                String.class);

        long started = System.nanoTime();
        migrate(ds, "73");
        long ms = (System.nanoTime() - started) / 1_000_000;

        assertTrue(ms < 30_000, "V73 chạy " + ms + " ms trên 20k câu");
        assertEquals(before, db.queryForObject(
                "select md5(string_agg(id || ':' || payload::text || ':' || answer_version, ',' order by id)) from questions", String.class));
        assertEquals(0, db.queryForObject("select count(*) from questions where type not in ('SPEAKING', 'GAP_FILL')", Integer.class));
        assertEquals(PER_TYPE, db.queryForObject("select count(*) from questions where type = 'SPEAKING' and variant = 'AFTER_AUDIO'", Integer.class));
        for (String v : new String[] {"VIDEO_SHORT", "VIDEO_CUE", "VIDEO_DISCUSS", "VIDEO_PICTURE"}) {
            assertEquals(PER_TYPE, db.queryForObject("select count(*) from questions where type = 'SPEAKING' and variant = ?", Integer.class, v), v);
        }
        assertEquals(5_000, db.queryForObject("select count(*) from questions where type = 'SPEAKING' and variant is null", Integer.class));
        assertEquals(5_000, db.queryForObject("select count(*) from questions where type = 'GAP_FILL' and variant = 'DICTATION'", Integer.class));
        assertEquals(4 * PER_TYPE, db.queryForObject("select count(*) from student_answers where credit = 0.5", Integer.class));
        System.out.println("V73 load: " + ms + " ms");
    }

    /**
     * Ràng buộc ở DB: CHECK type v12 chặn 5 tên cũ; CHECK variant là danh sách chung (như V70/V71, không ghép theo type), nên chặn
     * biến thể nói ghép sai type là việc của validator (SpeakingVariantPr6TesterTest). Test ghi lại hành vi hiện tại.
     */
    @Test
    void dbChecksBlockRetiredTypesButDoNotPairVariantWithType() {
        DataSource ds = TestPostgres.freshDatabase();
        JdbcTemplate db = new JdbcTemplate(ds);
        migrate(ds, "73");
        long course = insert(db, "courses", Map.of("slug", "v73-ck", "title", "Khóa", "status", "PUBLISHED"));
        long level = insert(db, "course_levels", Map.of("course_id", course, "code", "A", "title", "A", "status", "PUBLISHED"));
        long topic = insert(db, "topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        long bank = insert(db, "question_banks", Map.of("topic_id", topic, "title", "Ck", "mode", "PRACTICE"));
        String sql = "insert into questions (bank_id, type, prompt, payload, variant) values (?, ?, 'x', '{}'::jsonb, ?)";
        assertThrows(DataIntegrityViolationException.class, () -> db.update(sql, bank, "VIDEO_SHORT", null));
        assertThrows(DataIntegrityViolationException.class, () -> db.update(sql, bank, "SPEAKING", "VIDEO_NOPE"));
        assertEquals(1, db.update(sql, bank, "SPEAKING", "VIDEO_CUE"));
        // không ghép type-variant ở DB (cùng cách với GAP_FILL/MATCH từ V70/V71)
        assertEquals(1, db.update(sql, bank, "SPEAKING", "TF"));
        assertEquals(1, db.update(sql, bank, "GAP_FILL", "AFTER_AUDIO"));
    }
}
