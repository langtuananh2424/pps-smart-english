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
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-202: 6 kiểu ngữ pháp cũ thành ORDER, PICK_IN_TEXT, FIX_ERROR, REWRITE; câu trả lời đã lưu, điểm và phiên bản đáp án giữ nguyên. */
class V72OrderMigrationTest {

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
        return db.queryForObject("""
                insert into questions (bank_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, ?, cast(? as jsonb), cast(? as jsonb), 4) returning id
                """, Long.class, bank, type, type, payload, key);
    }

    private static JsonNode json(String value) {
        try {
            return value == null ? null : JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void assertQuestion(long id, String type, String tags, String payload, String key) {
        var row = jdbc.queryForMap("select type, array_to_string(topic_tags, ',') as tags, payload::text, answer_key::text, answer_version from questions where id = ?", id);
        assertEquals(type, row.get("type"));
        assertEquals(tags, row.get("tags"));
        assertEquals(json(payload), json((String) row.get("payload")));
        assertEquals(json(key), json((String) row.get("answer_key")));
        assertEquals(4, row.get("answer_version"));
    }

    @Test
    void migratesEachLegacyTypeKeepingAnswersScoresAndTags() {
        migrate(dataSource, "71");
        long bank = bank(jdbc, "v72-order");
        long build = question(jdbc, bank, "GRAMMAR_BUILD", "{\"blocks\":[{\"id\":\"b2\",\"text\":\"was built\"},{\"id\":\"b1\",\"text\":\"The bridge\"},{\"id\":\"b3\",\"text\":\"by workers\"}]}",
                "{\"order\":[\"b1\",\"b2\",\"b3\"]}");
        long letters = question(jdbc, bank, "LETTER_ORDER", "{\"letters\":[{\"id\":\"k1\",\"ch\":\"t\"},{\"id\":\"k2\",\"ch\":\"a\"},{\"id\":\"k3\",\"ch\":\"c\"}]}", "{\"word\":\"cat\"}");
        long identify = question(jdbc, bank, "GRAMMAR_IDENTIFY", "{\"tokens\":[\"a\",\"b\",\"c\"]}", "{\"spans\":[{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"}]}");
        long fix = question(jdbc, bank, "GRAMMAR_SPOT_FIX", "{\"tokens\":[\"a\",\"b\"]}", "{\"position\":1,\"corrections\":[\"x\"]}");
        long connective = question(jdbc, bank, "CONNECTIVE_REWRITE", "{\"sentence\":\"s\",\"requiredWord\":\"although\"}", "{\"acceptedAnswers\":[\"Although a, b.\"]}");
        long connectiveNoKey = question(jdbc, bank, "CONNECTIVE_REWRITE", "{\"sentence\":\"s\",\"requiredWord\":\"however\"}", null);
        long grammar = question(jdbc, bank, "GRAMMAR_REWRITE", "{\"sentence\":\"s\",\"requiredElement\":\"PASSIVE\"}", "{\"acceptedAnswers\":[]}");
        jdbc.update("update questions set topic_tags = array['CONNECTIVE','GRAMMAR']::varchar[] where id = ?", build);
        jdbc.update("update questions set topic_tags = array['CONNECTIVE']::varchar[] where id in (?, ?)", grammar, fix);

        long user = insert(jdbc, "users", Map.of("email", "v72-order@example.test"));
        long attempt = insert(jdbc, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 3));
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, '{"order":["b1","b2","b3"]}', true, 1, 4), (?, ?, '{"order":["k3","k2","k1"]}', true, 1, 4),
                       (?, ?, '{"spans":[{"start":0,"end":1,"element":"PASSIVE"}]}', true, 1, 4)
                """, attempt, build, attempt, letters, attempt, identify);

        migrate(dataSource, "72");

        // GRAMMAR_BUILD: id khối đổi sang id ngẫu nhiên (không lộ thứ tự), đáp án accepted theo thứ tự đúng
        var buildRow = jdbc.queryForMap("select type, array_to_string(topic_tags, ',') as tags, payload::text, answer_key::text from questions where id = ?", build);
        assertEquals("ORDER", buildRow.get("type"));
        assertEquals("CONNECTIVE,GRAMMAR", buildRow.get("tags"));
        assertEquals(json("{\"accepted\":[\"The bridge was built by workers\"]}"), json((String) buildRow.get("answer_key")));
        var units = json((String) buildRow.get("payload"));
        assertEquals("SPACE", units.get("join").asText());
        var newIds = new java.util.HashMap<String, String>();
        units.get("units").forEach(u -> newIds.put(u.get("text").asText(), u.get("id").asText()));
        assertEquals(java.util.Set.of("was built", "The bridge", "by workers"), newIds.keySet());
        assertEquals(3, new java.util.HashSet<>(newIds.values()).size());
        newIds.values().forEach(id -> org.junit.jupiter.api.Assertions.assertTrue(id.matches("[0-9a-f]{6}"), id));
        assertEquals(List.of("was built", "The bridge", "by workers"), units.get("units").findValuesAsText("text"));
        String remapped = "{\"order\": [\"" + newIds.get("The bridge") + "\", \"" + newIds.get("was built") + "\", \"" + newIds.get("by workers") + "\"]}";
        assertQuestion(letters, "ORDER", "", "{\"units\":[{\"id\":\"k1\",\"text\":\"t\"},{\"id\":\"k2\",\"text\":\"a\"},{\"id\":\"k3\",\"text\":\"c\"}],\"join\":\"NONE\"}",
                "{\"accepted\":[\"cat\"]}");
        assertQuestion(identify, "PICK_IN_TEXT", "GRAMMAR", "{\"tokens\":[\"a\",\"b\",\"c\"],\"select\":\"PHRASE\",\"scoring\":\"PARTIAL\"}",
                "{\"spans\":[{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"}]}");
        assertQuestion(fix, "FIX_ERROR", "CONNECTIVE,GRAMMAR", "{\"tokens\":[\"a\",\"b\"]}", "{\"position\":1,\"corrections\":[\"x\"]}");
        assertQuestion(connective, "REWRITE", "CONNECTIVE", "{\"sentence\":\"s\",\"requiredWord\":\"although\"}", "{\"accepted\":[\"Although a, b.\"]}");
        assertQuestion(connectiveNoKey, "REWRITE", "CONNECTIVE", "{\"sentence\":\"s\",\"requiredWord\":\"however\"}", null);
        assertQuestion(grammar, "REWRITE", "CONNECTIVE,GRAMMAR", "{\"sentence\":\"s\",\"requiredElement\":\"PASSIVE\"}", "{\"accepted\":[]}");

        // câu trả lời đổi theo id mới (giữ thứ tự đúng); điểm và phiên bản đáp án không đổi
        var rows = jdbc.queryForList("select answer::text as answer, is_correct, credit, answer_version from student_answers order by id");
        assertEquals(List.of(remapped, "{\"order\": [\"k3\", \"k2\", \"k1\"]}", "{\"spans\": [{\"end\": 1, \"start\": 0, \"element\": \"PASSIVE\"}]}"),
                rows.stream().map(r -> (String) r.get("answer")).toList());
        rows.forEach(r -> {
            assertEquals(true, r.get("is_correct"));
            assertEquals(0, BigDecimal.ONE.compareTo((BigDecimal) r.get("credit")));
            assertEquals(4, r.get("answer_version"));
        });

        for (String retired : List.of("GRAMMAR_BUILD", "LETTER_ORDER", "GRAMMAR_IDENTIFY", "GRAMMAR_SPOT_FIX", "CONNECTIVE_REWRITE", "GRAMMAR_REWRITE")) {
            assertThrows(DataIntegrityViolationException.class, () -> question(jdbc, bank, retired, null, null), retired);
        }
        for (String type : List.of("ORDER", "PICK_IN_TEXT", "FIX_ERROR", "REWRITE")) {
            question(jdbc, bank, type, null, null);
        }
    }

    @Test
    void migratesAnEmptyDatabase() {
        migrate(dataSource, "72");
        assertEquals(0, jdbc.queryForObject("select count(*) from questions", Integer.class));
    }

    /** setup chèn dữ liệu không đổi được; V72 phải dừng và không để dấu vết nửa vời. */
    private void expectAbort(String label, String payload, String key) {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        migrate(ds, "71");
        long bank = bank(db, "v72-tx");
        long ok = question(db, bank, "GRAMMAR_IDENTIFY", "{\"tokens\":[\"a\"]}", "{\"spans\":[{\"start\":0,\"end\":0,\"element\":\"PASSIVE\"}]}");
        question(db, bank, "GRAMMAR_BUILD", payload, key);
        assertThrows(FlywayException.class, () -> migrate(ds, "72"), label);
        assertEquals("GRAMMAR_IDENTIFY", db.queryForObject("select type from questions where id = ?", String.class, ok));
    }

    @Test
    void buildKeyThatDoesNotMatchTheBlocksAbortsTheWholeMigrationAtomically() {
        String blocks = "{\"blocks\":[{\"id\":\"b1\",\"text\":\"a\"},{\"id\":\"b2\",\"text\":\"b\"}]}";
        expectAbort("id lạ trong order", blocks, "{\"order\":[\"b1\",\"b9\"]}");
        expectAbort("order không phải mảng", blocks, "{\"order\":\"b1b2\"}");
        expectAbort("không có blocks", "{}", "{\"order\":[\"b1\"]}");
        expectAbort("order lặp id", "{\"blocks\":[{\"id\":\"b1\",\"text\":\"a\"},{\"id\":\"b2\",\"text\":\"b\"}]}", "{\"order\":[\"b1\",\"b1\"]}");
        expectAbort("order thiếu id", blocks, "{\"order\":[\"b1\"]}");
        expectAbort("id khối lặp", "{\"blocks\":[{\"id\":\"b1\",\"text\":\"a\"},{\"id\":\"b1\",\"text\":\"b\"}]}", "{\"order\":[\"b1\",\"b1\"]}");
    }
}
