package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.support.TestPostgres;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-202: bản cũ có bài đã nộp, quiz và nháp được nâng lên cùng các kiểu câu. */
class V69QuestionChoiceMigrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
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

    private long bank() {
        long course = insert("courses", Map.of("slug", "v69-choice", "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", topic, "title", "V69", "mode", "PRACTICE"));
    }

    private long question(long bank, Long group, String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, ?, ?, cast(? as jsonb), cast(? as jsonb), 4) returning id
                """, Long.class, bank, group, type, type, payload, key);
    }

    private void assertQuestion(long id, String type, String variant, String tags, String payload, String key) {
        var row = jdbc.queryForMap("""
                select type, variant, array_to_string(topic_tags, ',') as tags, payload::text, answer_key::text, answer_version
                from questions where id = ?
                """, id);
        assertEquals(type, row.get("type"));
        assertEquals(variant, row.get("variant"));
        assertEquals(tags, row.get("tags"));
        assertEquals(json(payload), json((String) row.get("payload")));
        assertEquals(json(key), json((String) row.get("answer_key")));
        assertEquals(4, row.get("answer_version"));
    }

    private static JsonNode json(String value) {
        try {
            return value == null ? null : JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void assertAnswer(String expected, String sql, Object... args) {
        assertEquals(json(expected), json(jdbc.queryForObject(sql, String.class, args)));
    }

    @Test
    void migratesEachLegacyTypeAndAllStoredAnswerShapesPreservingScores() {
        migrate("68");
        long bank = bank();
        long group = insert("question_groups", Map.of("bank_id", bank, "title", "Video", "video_youtube_id", "dQw4w9WgXcQ",
                "video_duration_sec", 100));
        long plain = question(bank, null, "MCQ", null, null);
        long connective = question(bank, null, "CONNECTIVE_MCQ", null, null);
        long multi = question(bank, null, "CHOICE_MULTI", "{\"scoring\":\"PARTIAL\"}", null);
        long multiDefault = question(bank, null, "CHOICE_MULTI", null, null);
        long videoOne = question(bank, group, "VIDEO_CONNECTIVE", "{\"multiple\":false}", null);
        long videoImplicit = question(bank, group, "VIDEO_CONNECTIVE", null, null);
        long videoMany = question(bank, group, "VIDEO_CONNECTIVE", "{\"multiple\":true}", null);
        long tf = question(bank, null, "TRUE_FALSE", "{\"options\":[\"TRUE\",\"FALSE\"]}", "{\"answer\":\"FALSE\"}");
        long tfng = question(bank, null, "TRUE_FALSE", "{\"options\":[\"TRUE\",\"FALSE\",\"NOT_GIVEN\"],\"statement\":\"A\"}",
                "{\"answer\":\"NOT_GIVEN\"}");
        long ynng = question(bank, null, "TRUE_FALSE", "{\"options\":[\"YES\",\"NO\",\"NOT_GIVEN\"]}", "{\"answer\":\"NO\"}");
        long ieltsTfng = question(bank, null, "IELTS_TFNG", "{\"statement\":\"B\"}", "{\"value\":\"TRUE\"}");
        long ieltsYnng = question(bank, null, "IELTS_YNNG", "{\"statement\":\"C\"}", "{\"value\":\"YES\"}");
        long unaffected = question(bank, null, "FILL_TEXT", null, "{\"accepted\":[\"blue\"]}");

        long user = insert("users", Map.of("email", "v69-choice@example.test"));
        long attempt = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 4));
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, '{"choiceIds":[42,43]}', false, 0, 4),
                       (?, ?, '{"choiceIds":[43,44]}', true, 1, 4),
                       (?, ?, '{"value":"FALSE"}', true, 1, 4),
                       (?, ?, '{"choiceIds":[]}', false, 0, 4)
                """, attempt, videoOne, attempt, videoMany, attempt, tf, attempt, videoImplicit);
        jdbc.update("""
                insert into attempt_question_checks (attempt_id, question_id, answer)
                values (?, ?, '{"choiceIds":[43]}')
                """, attempt, videoOne);

        String before = """
                [{"questionId":%d,"answer":{"choiceIds":[42,43]},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"choiceIds":[43,44]}},
                 {"questionId":%d,"answer":{"choiceIds":[]}}]
                """.formatted(videoOne, videoMany, videoImplicit);
        String after = """
                [{"questionId":%d,"answer":{"choiceId":null},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"choiceIds":[43,44]}},
                 {"questionId":%d,"answer":{"choiceId":null}}]
                """.formatted(videoOne, videoMany, videoImplicit);
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", before, attempt);
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) values (?, ?, cast(? as jsonb))",
                attempt, group, before);
        long placement = jdbc.queryForObject("""
                insert into placement_attempts (bank_id, user_id, started_at, time_limit_sec, deadline_at, draft_answers, answers)
                values (?, ?, current_timestamp, 120, current_timestamp + interval '2 minutes', cast(? as jsonb), cast(? as jsonb))
                returning id
                """, Long.class, bank, user, before, before);

        migrate("69");

        assertQuestion(plain, "CHOICE_ONE", null, "", null, null);
        assertQuestion(connective, "CHOICE_ONE", null, "CONNECTIVE", null, null);
        assertQuestion(multi, "CHOICE_MANY", null, "", "{\"scoring\":\"PARTIAL\"}", null);
        assertQuestion(multiDefault, "CHOICE_MANY", null, "", null, null);
        assertQuestion(videoOne, "CHOICE_ONE", null, "CONNECTIVE", null, null);
        assertQuestion(videoImplicit, "CHOICE_ONE", null, "CONNECTIVE", null, null);
        assertQuestion(videoMany, "CHOICE_MANY", null, "CONNECTIVE", "{\"scoring\":\"ALL\"}", null);
        assertQuestion(tf, "TRUE_FALSE", "TF", "", null, "{\"value\":\"FALSE\"}");
        assertQuestion(tfng, "TRUE_FALSE", "TFNG", "", "{\"statement\":\"A\"}", "{\"value\":\"NOT_GIVEN\"}");
        assertQuestion(ynng, "TRUE_FALSE", "YNNG", "", null, "{\"value\":\"NO\"}");
        assertQuestion(ieltsTfng, "TRUE_FALSE", "TFNG", "", "{\"statement\":\"B\"}", "{\"value\":\"TRUE\"}");
        assertQuestion(ieltsYnng, "TRUE_FALSE", "YNNG", "", "{\"statement\":\"C\"}", "{\"value\":\"YES\"}");
        assertQuestion(unaffected, "FILL_TEXT", null, "", null, "{\"accepted\":[\"blue\"]}");

        String answer = "select answer::text from student_answers where attempt_id = ? and question_id = ?";
        // [42,43] cũ vốn sai: không lấy phần tử đầu để khỏi thành đúng khi chấm lại
        assertAnswer("{\"choiceId\":null}", answer, attempt, videoOne);
        assertAnswer("{\"choiceIds\":[43,44]}", answer, attempt, videoMany);
        assertAnswer("{\"choiceId\":null}", answer, attempt, videoImplicit);
        assertAnswer("{\"value\":\"FALSE\"}", answer, attempt, tf);
        assertAnswer("{\"choiceId\":43}", "select answer::text from attempt_question_checks where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from student_exercise_attempts where id = ?", attempt);
        assertAnswer(after, "select answers::text from attempt_video_groups where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from placement_attempts where id = ?", placement);
        assertAnswer(after, "select answers::text from placement_attempts where id = ?", placement);

        var grade = jdbc.queryForMap("select answer_version, is_correct, credit from student_answers where attempt_id = ? and question_id = ?",
                attempt, videoOne);
        assertEquals(4, grade.get("answer_version"));
        assertEquals(false, grade.get("is_correct"));
        assertEquals(0, BigDecimal.ZERO.compareTo((BigDecimal) grade.get("credit")));

        for (String retired : List.of("MCQ", "CONNECTIVE_MCQ", "CHOICE_MULTI", "VIDEO_CONNECTIVE", "IELTS_TFNG", "IELTS_YNNG")) {
            assertThrows(DataIntegrityViolationException.class, () -> question(bank, null, retired, null, null));
        }
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update questions set variant = 'UNKNOWN' where id = ?", tf));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update questions set topic_tags = array['UNKNOWN'] where id = ?", plain));
    }
}
