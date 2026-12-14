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
 * Tester D-202, mục P0 "migration trên dữ liệu lớn": V71 đổi câu trả lời đã lưu trong một giao dịch. Đo thời gian với 300 câu cũ
 * (ghép IELTS và chọn trong danh sách), 3.000 câu trả lời và 1.000 lượt có nháp 30 câu.
 *
 * Dữ liệu thu nhỏ: 300 câu, 3.000 câu trả lời, 1.000 lượt nháp x 30 câu; mục đích bắt lỗi chậm tuyến tính. Cỡ đủ (10.000 lượt) đã đo: V71 khoảng 23 giây, ghi trong mô tả PR.
 */
class V71LoadTesterTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    @Test
    void migratesLargeAnswerTablesInBoundedTime() {
        migrate("70");
        long course = insert("courses", Map.of("slug", "v71-load", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        long user = insert("users", Map.of("email", "v71-load@example.test"));
        long group = jdbc.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', "
                + "'{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}'::jsonb) returning id", Long.class, bank);
        jdbc.update("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key)
                select ?, case when g % 2 = 0 then ? end, case when g % 2 = 0 then 'IELTS_MATCH_INFO' else 'GAP_FILL' end, 'p',
                       case when g % 2 = 0 then '{"statement":"s"}'::jsonb
                            else '{"text":"{1}","gaps":[{"id":"1","mode":"SELECT","options":[{"id":"A","text":"a"},{"id":"B","text":"b"}]}]}'::jsonb end,
                       case when g % 2 = 0 then '{"option":"a"}'::jsonb else '{"gaps":{"1":{"option":"b"}}}'::jsonb end
                from generate_series(1, 300) g
                """, bank, group);
        long q0 = jdbc.queryForObject("select min(id) from questions", Long.class);
        jdbc.update("""
                insert into student_exercise_attempts (bank_id, user_id, max_score, submitted_at, draft_answers)
                select ?, ?, 10, current_timestamp, (
                    select jsonb_agg(jsonb_build_object('questionId', ? + (g * 7 + i) % 300,
                        'answer', case when (g * 7 + i) % 2 = 0 then '{"gaps":{"1":"B"}}'::jsonb else '{"option":"A"}'::jsonb end))
                    from generate_series(1, 30) i)
                from generate_series(1, 1000) g
                """, bank, user, q0);
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit)
                select a.id, ? + (a.id * 13 + i) % 300, '{"option":"a"}', true, 1
                from (select id from student_exercise_attempts order by id limit 300) a, generate_series(1, 10) i
                """, q0);

        long started = System.nanoTime();
        migrate("71");
        long ms = (System.nanoTime() - started) / 1_000_000;

        assertEquals(0, jdbc.queryForObject("select count(*) from questions where type not in ('MATCH', 'GAP_FILL')", Integer.class));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from student_exercise_attempts a, jsonb_array_elements(a.draft_answers) e where jsonb_exists(e->'answer', 'option')
                """, Integer.class));
        System.out.println("V71 on 3k questions / 30k answers / 10k drafts x30: " + ms + " ms");
        assertTrue(ms < 120_000, "V71 mất " + ms + " ms");
    }
}
