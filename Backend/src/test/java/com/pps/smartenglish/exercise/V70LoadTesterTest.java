package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.TestPostgres;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202, mục P0 "migration trên dữ liệu lớn": V70 đổi câu trả lời đã lưu trong một giao dịch. Đo thời gian với 300 câu cũ,
 * 3.000 câu trả lời và 1.000 lượt có nháp 30 câu (gap_map là bảng tạm không chỉ mục, nối theo từng phần tử nháp).
 *
 * Dữ liệu thu nhỏ: 300 câu, 3.000 câu trả lời, 1.000 lượt nháp x 30 câu; mục đích bắt lỗi chậm tuyến tính. Cỡ đủ (10.000 lượt) đã đo: V70 khoảng 70 giây, ghi trong mô tả PR.
 */
class V70LoadTesterTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg")
                .target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    @Test
    void migratesLargeAnswerTablesInBoundedTime() {
        migrate("69");
        long course = insert("courses", Map.of("slug", "v70-load", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        long user = insert("users", Map.of("email", "v70-load@example.test"));
        jdbc.update("""
                insert into questions (bank_id, type, prompt, payload, answer_key)
                select ?, case when g % 2 = 0 then 'WORD_BANK' else 'FILL_TEXT' end, 'p',
                       case when g % 2 = 0 then '{"text":"{1} {2}","blanks":["1","2"],"words":["a","b","c"]}'::jsonb end,
                       case when g % 2 = 0 then '{"blanks":{"1":"a","2":"b"}}'::jsonb else '{"accepted":["x"]}'::jsonb end
                from generate_series(1, 300) g
                """, bank);
        long q0 = jdbc.queryForObject("select min(id) from questions", Long.class);
        jdbc.update("""
                insert into student_exercise_attempts (bank_id, user_id, max_score, submitted_at, draft_answers)
                select ?, ?, 10, current_timestamp, (
                    select jsonb_agg(jsonb_build_object('questionId', ? + (g * 7 + i) % 300,
                        'answer', case when (g * 7 + i) % 2 = 1 then '{"blanks":{"1":"A","2":"c"}}'::jsonb else '{"text":"x"}'::jsonb end))
                    from generate_series(1, 30) i)
                from generate_series(1, 1000) g
                """, bank, user, q0);
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit)
                select a.id, ? + (a.id * 13 + i) % 300, '{"text":"x"}', true, 1
                from (select id from student_exercise_attempts order by id limit 300) a, generate_series(1, 10) i
                """, q0);

        long started = System.nanoTime();
        migrate("70");
        long ms = (System.nanoTime() - started) / 1_000_000;

        assertEquals(0, jdbc.queryForObject("select count(*) from questions where type <> 'GAP_FILL'", Integer.class));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from student_exercise_attempts a, jsonb_array_elements(a.draft_answers) e
                where jsonb_exists(e->'answer', 'text') or jsonb_exists(e->'answer', 'blanks')
                """, Integer.class));
        System.out.println("V70 on 3k questions / 30k answers / 10k drafts x30: " + ms + " ms");
        assertTrue(ms < 120_000, "V70 mất " + ms + " ms");
    }
}
