package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.MatchVariant;
import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202: dữ liệu V71 sinh ra phải qua được kiểm tra mới (MatchValidator, id key nằm trong LayoutIndex đúng kind),
 * để CMS mở rồi lưu lại câu cũ không bị từ chối; kèm các hình dạng nháp lạ không làm migration hỏng.
 */
class V71MigratedDataTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private long bank;

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private long question(Long group, String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key) values (?, ?, ?, 'p', cast(? as jsonb), cast(? as jsonb)) returning id
                """, Long.class, bank, group, type, payload, key);
    }

    private long group(String layout) {
        return jdbc.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', cast(? as jsonb)) returning id", Long.class, bank, layout);
    }

    private static JsonNode json(Object v) {
        try {
            return v == null ? null : JSON.readTree((String) v);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void seed() {
        long course = insert("courses", Map.of("slug", "v71-valid", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
    }

    @Test
    void everyMigratedMatchRowPassesTheNewChecks() {
        migrate("70");
        seed();
        long options = group("{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"i\",\"text\":\"a\"},{\"id\":\"ii\",\"text\":\"b\"},{\"id\":\"iii\",\"text\":\"c\"}],\"reuse\":true}");
        long map = group("{\"kind\":\"MAP\",\"assetId\":7,\"title\":\"Plan\",\"options\":[{\"id\":\"A\",\"x\":0,\"y\":100},{\"id\":\"B\",\"x\":50.5,\"y\":3}]}");
        question(null, "MATCH_OPTIONS", "{\"items\":[{\"id\":\"1\",\"text\":\"x\"}],\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}],\"scoring\":\"PARTIAL\"}",
                "{\"matches\":{\"1\":\"B\"}}");
        question(null, "CONNECTIVE_MATCH", "{\"left\":[{\"id\":\"l1\",\"text\":\"x\"},{\"id\":\"l2\",\"text\":\"y\"}],\"right\":[{\"id\":\"r1\",\"text\":\"p\"},{\"id\":\"r2\",\"text\":\"q\"},{\"id\":\"r3\",\"text\":\"extra\"}]}",
                "{\"pairs\":{\"l1\":\"r2\",\"l2\":\"r1\"}}");
        question(options, "IELTS_MATCH_HEADINGS", "{\"paragraph\":\"Paragraph A\"}", "{\"option\":\" III \"}");
        question(options, "IELTS_MATCHING", "{\"statement\":\"S\"}", "{\"option\":\"I\"}");
        long archived = question(options, "IELTS_MATCH_ENDINGS", "{\"stem\":\"He\"}", "{\"option\":\"Ii\"}");
        jdbc.update("update questions set archived_at = current_timestamp where id = ?", archived);
        question(map, "IELTS_MAP", "{\"label\":\"Café\"}", "{\"option\":\"b\"}");

        migrate("71");

        var match = new MatchValidator();
        var rows = jdbc.queryForList("""
                select q.id, q.variant, q.payload::text as payload, q.answer_key::text as answer_key, g.layout::text as layout
                from questions q left join question_groups g on g.id = q.group_id where q.type = 'MATCH' order by q.id
                """);
        assertEquals(6, rows.size());
        for (var r : rows) {
            String variant = (String) r.get("variant");
            JsonNode payload = json(r.get("payload"));
            JsonNode key = json(r.get("answer_key"));
            assertDoesNotThrow(() -> match.validate(new QuestionDraft(payload, key, List.of(), variant, List.of()), Set.of()), r.toString());
            if (payload.has("item")) {
                LayoutIndex idx = LayoutIndex.of(json(r.get("layout")));
                assertEquals(MatchVariant.layoutOf(variant), idx.kind(), r.toString());
                assertTrue(idx.ids().contains(key.path("option").asText()), "key phải là id nguyên văn của bố cục: " + r);
            }
        }
        assertEquals(List.of("iii", "i", "ii", "B"), jdbc.queryForList(
                "select answer_key->>'option' from questions where payload ? 'item' order by id", String.class));
    }

    @Test
    void oddDraftShapesAreLeftAloneAndDuplicatesAreAllConverted() {
        migrate("70");
        seed();
        long options = group("{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}");
        long q = question(options, "IELTS_MATCH_INFO", "{\"statement\":\"s\"}", "{\"option\":\"a\"}");
        long user = insert("users", Map.of("email", "v71-odd@example.test"));
        String drafts = """
                [{"questionId":%1$d,"answer":{"option":"b"}},
                 {"questionId":%1$d,"answer":{"option":"a"}},
                 {"questionId":"%1$d","answer":{"option":"a"}},
                 {"questionId":%1$d},
                 {"questionId":%1$d,"answer":null},
                 {"questionId":%1$d,"answer":"a"},
                 7,
                 null]
                """.formatted(q);
        long a1 = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", drafts, a1);
        long a2 = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", "{\"questionId\":" + q + "}", a2);
        long a3 = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        jdbc.update("update student_exercise_attempts set draft_answers = '[]'::jsonb where id = ?", a3);

        migrate("71");

        assertEquals(json("""
                [{"questionId":%1$d,"answer":{"value":"B"}},
                 {"questionId":%1$d,"answer":{"value":"A"}},
                 {"questionId":"%1$d","answer":{"option":"a"}},
                 {"questionId":%1$d},
                 {"questionId":%1$d,"answer":null},
                 {"questionId":%1$d,"answer":"a"},
                 7,
                 null]
                """.formatted(q)), json(jdbc.queryForObject("select draft_answers::text from student_exercise_attempts where id = ?", String.class, a1)));
        assertEquals(json("{\"questionId\":" + q + "}"), json(jdbc.queryForObject("select draft_answers::text from student_exercise_attempts where id = ?", String.class, a2)));
        assertEquals(json("[]"), json(jdbc.queryForObject("select draft_answers::text from student_exercise_attempts where id = ?", String.class, a3)));
    }
}
