package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-202: id khối GRAMMAR_BUILD đổi ngẫu nhiên ở V72; câu trả lời đã lưu đổi theo và chấm y như trước. */
class V72OrderRemapTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private static void migrate(DataSource ds, String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private static long insert(JdbcTemplate db, String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(db).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private static long bank(JdbcTemplate db, String slug) {
        long course = insert(db, "courses", Map.of("slug", slug, "title", "Khóa", "status", "PUBLISHED"));
        long level = insert(db, "course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long topic = insert(db, "topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
        return insert(db, "question_banks", Map.of("topic_id", topic, "title", "V72", "mode", "PRACTICE"));
    }

    private static long question(JdbcTemplate db, long bank, String type, String payload, String key) {
        return db.queryForObject("insert into questions (bank_id, type, prompt, payload, answer_key, answer_version) values (?, ?, ?, cast(? as jsonb), cast(? as jsonb), 4) returning id",
                Long.class, bank, type, type, payload, key);
    }

    private static List<String> ids(JsonNode array) {
        return java.util.stream.StreamSupport.stream(array.spliterator(), false).map(JsonNode::asText).toList();
    }

    private static JsonNode json(String value) {
        try {
            return JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** Câu trả lời {order} của GRAMMAR_BUILD ở cả 6 nơi lưu đổi theo id mới và vẫn chấm đúng bằng OrderGrader. */
    @Test
    void remapsStoredOrderAnswersInAllSixTablesAndTheyStillGradeTheSame() {
        migrate(dataSource, "71");
        long bank = bank(jdbc, "v72-remap");
        long build = question(jdbc, bank, "GRAMMAR_BUILD", "{\"blocks\":[{\"id\":\"b1\",\"text\":\"I\"},{\"id\":\"b2\",\"text\":\"like\"},{\"id\":\"b3\",\"text\":\"tea\"}]}",
                "{\"order\":[\"b1\",\"b2\",\"b3\"]}");
        long user = insert(jdbc, "users", Map.of("email", "v72-remap@example.test"));
        long attempt = insert(jdbc, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        String wrong = "{\"order\":[\"b3\",\"b2\",\"b1\"]}";
        jdbc.update("insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version) values (?, ?, cast(? as jsonb), false, 0, 4)", attempt, build, wrong);
        jdbc.update("insert into attempt_question_checks (attempt_id, question_id, answer) values (?, ?, '{\"order\":[\"b1\",\"b2\",\"b3\"]}')", attempt, build);
        String saved = "[{\"questionId\":%d,\"answer\":{\"order\":[\"b1\",\"b2\",\"b3\"]},\"timeSpentMs\":9},{\"questionId\":999999,\"answer\":{\"order\":[\"b1\"]}}]".formatted(build);
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", saved, attempt);
        long video = insert(jdbc, "question_groups", Map.of("bank_id", bank, "title", "Video", "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 100));
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) values (?, ?, cast(? as jsonb))", attempt, video, saved);
        jdbc.update("""
                insert into placement_attempts (bank_id, user_id, started_at, time_limit_sec, deadline_at, draft_answers, answers)
                values (?, ?, current_timestamp, 120, current_timestamp + interval '2 minutes', cast(? as jsonb), cast(? as jsonb))
                """, bank, user, saved, saved);

        migrate(dataSource, "72");

        var units = json(jdbc.queryForObject("select payload::text from questions where id = ?", String.class, build));
        var idOf = new java.util.HashMap<String, String>();
        units.get("units").forEach(u -> idOf.put(u.get("text").asText(), u.get("id").asText()));
        List<String> correct = List.of(idOf.get("I"), idOf.get("like"), idOf.get("tea"));
        var grader = new GraderRegistry(List.of(new OrderGrader()));
        var input = new GradingInput(
                json(jdbc.queryForObject("select answer_key::text from questions where id = ?", String.class, build)), java.util.Set.of(), units, null);
        java.util.function.Predicate<JsonNode> full = a -> Credit.isFull(grader.credit(QuestionType.ORDER, input, a));

        var stored = json(jdbc.queryForObject("select answer::text from student_answers where attempt_id = ?", String.class, attempt));
        assertEquals(List.of(idOf.get("tea"), idOf.get("like"), idOf.get("I")), ids(stored.get("order")), "bài sai vẫn sai, đổi theo id mới");
        assertFalse(full.test(stored));
        var check = json(jdbc.queryForObject("select answer::text from attempt_question_checks where attempt_id = ?", String.class, attempt));
        assertEquals(correct, ids(check.get("order")));
        assertTrue(full.test(check));
        for (String sql : List.of("select draft_answers::text from student_exercise_attempts where id = ?", "select answers::text from attempt_video_groups where attempt_id = ?")) {
            assertSaved(json(jdbc.queryForObject(sql, String.class, attempt)), build, correct, full);
        }
        for (String col : List.of("draft_answers", "answers")) {
            assertSaved(json(jdbc.queryForObject("select " + col + "::text from placement_attempts where bank_id = ?", String.class, bank)), build, correct, full);
        }
    }

    private static void assertSaved(JsonNode saved, long build, List<String> correct, java.util.function.Predicate<JsonNode> full) {
        assertEquals(build, saved.get(0).get("questionId").asLong());
        assertEquals(9, saved.get(0).get("timeSpentMs").asInt()); // thông tin ngoài answer giữ nguyên
        assertEquals(correct, ids(saved.get(0).get("answer").get("order")));
        assertTrue(full.test(saved.get(0).get("answer")));
        assertEquals("b1", saved.get(1).get("answer").get("order").get(0).asText()); // câu khác không bị đụng
    }
}
