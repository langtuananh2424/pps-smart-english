package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** Tester PR 5 D-202: V72 trên PostgreSQL thật, các ca biên ngoài test của coder và tải ~10k câu. Ca "LỖI" fail trên code hiện tại. */
class V72MigrationTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final GraderRegistry registry = new GraderRegistry(List.of(new OrderGrader(), new PickInTextGrader(), new FixErrorGrader()));

    private static void migrate(DataSource ds, String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private static long insert(JdbcTemplate db, String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(db).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private static long bank(JdbcTemplate db) {
        long course = insert(db, "courses", Map.of("slug", "v72t-" + System.nanoTime(), "title", "K", "status", "PUBLISHED"));
        long level = insert(db, "course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert(db, "topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        return insert(db, "question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
    }

    private static long question(JdbcTemplate db, long bank, String type, String payload, String key) {
        return db.queryForObject("insert into questions (bank_id, type, prompt, payload, answer_key) values (?, ?, 'p', cast(? as jsonb), cast(? as jsonb)) returning id",
                Long.class, bank, type, payload, key);
    }

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** LỖI (thấp): khóa order lặp id (khối không lặp) hoặc thiếu khối vẫn qua bước kiểm trước, sinh accepted sai lệch với units. */
    @Test
    void buildKeyWithRepeatedOrMissingIdAborts() {
        String blocks = "{\"blocks\":[{\"id\":\"b1\",\"text\":\"a\"},{\"id\":\"b2\",\"text\":\"b\"},{\"id\":\"b3\",\"text\":\"c\"}]}";
        for (String key : List.of("{\"order\":[\"b1\",\"b1\",\"b3\"]}", "{\"order\":[\"b1\",\"b2\"]}")) {
            var ds = TestPostgres.freshDatabase();
            var db = new JdbcTemplate(ds);
            migrate(ds, "71");
            question(db, bank(db), "GRAMMAR_BUILD", blocks, key);
            assertThrows(FlywayException.class, () -> migrate(ds, "72"), key);
        }
    }

    /**
     * LỖI (trung bình): GRAMMAR_BUILD cũ cho tới 100 khối (JsonRules.LIST_MAX), ORDER chỉ chấm tới 30. Câu 31+ khối qua V72 im lặng,
     * rồi bài đúng cũ chấm lại thành sai và không học viên nào làm đúng được nữa. Mong đợi: V72 dừng, hoặc grader vẫn chấm đúng.
     */
    @Test
    void buildWithMoreThanThirtyBlocksStillGradesTheOldCorrectAnswer() {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        migrate(ds, "71");
        String blocks = IntStream.range(0, 31).mapToObj(i -> "{\"id\":\"b" + i + "\",\"text\":\"w" + i + "\"}").collect(Collectors.joining(","));
        String order = IntStream.range(0, 31).mapToObj(i -> "\"b" + i + "\"").collect(Collectors.joining(","));
        long q = question(db, bank(db), "GRAMMAR_BUILD", "{\"blocks\":[" + blocks + "]}", "{\"order\":[" + order + "]}");
        try {
            migrate(ds, "72");
        } catch (FlywayException stopped) {
            return; // dừng có chủ đích cũng chấp nhận
        }
        var row = db.queryForMap("select payload::text as p, answer_key::text as k from questions where id = ?", q);
        var input = new GradingInput(json((String) row.get("k")), Set.of(), json((String) row.get("p")), null);
        assertTrue(Credit.isFull(registry.credit(QuestionType.ORDER, input, json("{\"order\":[" + order + "]}"))),
                "bài đúng cũ (31 khối) chấm lại thành sai sau V72");
    }

    /** P0 tải: ~10k câu sáu kiểu cũ cùng 10k câu trả lời, V72 chạy một giao dịch, đổi đủ, không đụng câu trả lời. */
    @Test
    void migratesTenThousandQuestionsQuickly() {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        migrate(ds, "71");
        long bank = bank(db);
        long user = insert(db, "users", Map.of("email", "v72-load@example.test"));
        db.update("""
                insert into questions (bank_id, type, prompt, payload, answer_key, topic_tags)
                select ?, t.type, 'p', t.payload::jsonb, t.k::jsonb, case when g % 2 = 0 then array['GRAMMAR']::varchar[] else '{}'::varchar[] end
                from generate_series(1, 1700) g, (values
                  ('GRAMMAR_BUILD', '{"blocks":[{"id":"b2","text":"was built"},{"id":"b1","text":"The bridge"},{"id":"b3","text":"by workers"}]}', '{"order":["b1","b2","b3"]}'),
                  ('LETTER_ORDER', '{"letters":[{"id":"x1","ch":"t"},{"id":"x2","ch":"a"},{"id":"x3","ch":"c"}]}', '{"word":"cat"}'),
                  ('GRAMMAR_IDENTIFY', '{"tokens":["a","b"]}', '{"spans":[{"start":0,"end":0,"element":"PASSIVE"}]}'),
                  ('GRAMMAR_SPOT_FIX', '{"tokens":["a","b"]}', '{"position":1,"corrections":["x"]}'),
                  ('CONNECTIVE_REWRITE', '{"sentence":"s","requiredWord":"although"}', '{"acceptedAnswers":["Although s."]}'),
                  ('GRAMMAR_REWRITE', '{"sentence":"s","requiredElement":"PASSIVE"}', null)) as t(type, payload, k)
                """, bank);
        long attempt = insert(db, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        db.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                select ?, id, '{"order":["b1","b2","b3"]}', true, 1, 1 from questions where type = 'GRAMMAR_BUILD'
                """, attempt);
        String before = db.queryForObject("select md5(string_agg(is_correct::text || credit::text || answer_version::text, ',' order by id)) from student_answers", String.class);
        long t0 = System.nanoTime();
        migrate(ds, "72");
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 60_000, "V72 mất " + ms + " ms cho 10 200 câu");
        assertEquals(Map.of("ORDER", 3400L, "PICK_IN_TEXT", 1700L, "FIX_ERROR", 1700L, "REWRITE", 3400L), db.queryForList(
                "select type, count(*) as n from questions group by type").stream().collect(Collectors.toMap(r -> (String) r.get("type"), r -> (Long) r.get("n"))));
        assertEquals(0, db.queryForObject("select count(*) from questions where type = 'ORDER' and payload->>'join' = 'SPACE' and answer_key->'accepted'->>0 <> 'The bridge was built by workers'", Long.class));
        assertEquals(0, db.queryForObject("select count(*) from questions where type = 'REWRITE' and answer_key ? 'acceptedAnswers'", Long.class));
        // thẻ: không lặp; mọi kiểu ngữ pháp có GRAMMAR; viết lại từ nối có CONNECTIVE; LETTER_ORDER giữ nguyên thẻ cũ
        assertEquals(0, db.queryForObject("select count(*) from questions where cardinality(topic_tags) <> (select count(distinct t) from unnest(topic_tags) t)", Long.class));
        assertEquals(0, db.queryForObject("""
                select count(*) from questions where not 'GRAMMAR' = any(topic_tags)
                  and not (type = 'ORDER' and payload->>'join' = 'NONE') and not (type = 'REWRITE' and payload ? 'requiredWord')""", Long.class));
        assertEquals(0, db.queryForObject("select count(*) from questions where type = 'REWRITE' and payload ? 'requiredWord' and not 'CONNECTIVE' = any(topic_tags)", Long.class));
        assertEquals(850, db.queryForObject("select count(*) from questions where type = 'ORDER' and payload->>'join' = 'NONE' and cardinality(topic_tags) = 0", Long.class));
        // D-202: id khối được đổi ngẫu nhiên nên {order} đổi theo; điểm, đúng/sai, phiên bản đáp án giữ nguyên.
        assertEquals(before, db.queryForObject("select md5(string_agg(is_correct::text || credit::text || answer_version::text, ',' order by id)) from student_answers", String.class));
    }
}
