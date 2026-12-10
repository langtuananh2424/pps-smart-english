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

/** D-202: 14 kiểu điền chỗ trống cũ thành GAP_FILL, kèm câu trả lời đã lưu ở mọi bảng và bố cục TEXT_BANK. */
class V70GapFillMigrationTest {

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
        long course = insert("courses", Map.of("slug", "v70-gap", "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", topic, "title", "V70", "mode", "PRACTICE"));
    }

    private long question(long bank, Long group, String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, ?, ?, cast(? as jsonb), cast(? as jsonb), 4) returning id
                """, Long.class, bank, group, type, type, payload, key);
    }

    private long group(long bank, String layout) {
        return jdbc.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', cast(? as jsonb)) returning id",
                Long.class, bank, layout);
    }

    private static JsonNode json(String value) {
        try {
            return value == null ? null : JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void assertQuestion(long id, String variant, String tags, String payload, String key) {
        var row = jdbc.queryForMap("""
                select type, variant, array_to_string(topic_tags, ',') as tags, payload::text, answer_key::text, answer_version
                from questions where id = ?
                """, id);
        assertEquals("GAP_FILL", row.get("type"));
        assertEquals(variant, row.get("variant"));
        assertEquals(tags, row.get("tags"));
        assertEquals(json(payload), json((String) row.get("payload")));
        assertEquals(json(key), json((String) row.get("answer_key")));
        assertEquals(4, row.get("answer_version"));
    }

    private void assertAnswer(String expected, String sql, Object... args) {
        assertEquals(json(expected), json(jdbc.queryForObject(sql, String.class, args)));
    }

    @Test
    void migratesEachLegacyTypeAndAllStoredAnswerShapesPreservingScores() {
        migrate("69");
        long bank = bank();
        long layoutGroup = group(bank, "{\"kind\":\"TEXT\",\"html\":\"<p>{s1}</p>\"}");
        long bankGroup = group(bank, "{\"kind\":\"TEXT_BANK\",\"title\":\"T\",\"html\":\"<p>{b1}</p>\","
                + "\"words\":[{\"id\":\"w1\",\"text\":\"cat\"},{\"id\":\"w2\",\"text\":\"dog\"}],\"reuse\":true}");

        long fill = question(bank, null, "FILL_TEXT", "{\"maxWords\":2}", "{\"accepted\":[\"ice cream\",\"gelato\"]}");
        long fillPlain = question(bank, null, "FILL_TEXT", null, "{\"accepted\":[\"blue\"]}");
        long dictation = question(bank, null, "DICTATION", null, "{\"accepted\":[\"It is.\"]}");
        long cloze = question(bank, null, "CONNECTIVE_CLOZE", "{\"text\":\"I {1} home {b-2} it rained.\",\"blanks\":[\"1\",\"b-2\"],"
                + "\"labels\":{\"b-2\":\"Từ nối\"}}", "{\"blanks\":{\"1\":[\"stayed\"],\"b-2\":[\"because\",\"since\"]}}");
        long words = question(bank, null, "WORD_BANK", "{\"text\":\"The {1} chased the {2}.\",\"blanks\":[\"1\",\"2\"],"
                + "\"words\":[\"Cat\",\"mouse\",\" dog\"],\"allowReuse\":true,\"scoring\":\"ALL\"}", "{\"blanks\":{\"1\":\"dog \",\"2\":\"CAT\"}}");
        long wordsDefault = question(bank, null, "WORD_BANK", "{\"text\":\"{1}\",\"blanks\":[\"1\"],\"words\":[\"a\",\"b\"]}",
                "{\"blanks\":{\"1\":\"b\"}}");
        long listenForm = question(bank, layoutGroup, "LISTEN_FORM", "{\"slot\":\"s1\",\"maxWords\":2}", "{\"accepted\":[\"Tom\"]}");
        long ieltsForm = question(bank, layoutGroup, "IELTS_FORM", "{\"slot\":\"s2\"}", "{\"accepted\":[\"Tom\"]}");
        long summary = question(bank, layoutGroup, "IELTS_SUMMARY", "{\"slot\":\"s3\"}", "{\"accepted\":[\"dam\"]}");
        long note = question(bank, layoutGroup, "IELTS_NOTE", "{\"slot\":\"s4\"}", "{\"accepted\":[\"dam\"]}");
        long table = question(bank, layoutGroup, "IELTS_TABLE", "{\"slot\":\"s5\"}", "{\"accepted\":[\"dam\"]}");
        long flow = question(bank, layoutGroup, "IELTS_FLOWCHART", "{\"slot\":\"s6\"}", "{\"accepted\":[\"dam\"]}");
        long diagram = question(bank, layoutGroup, "IELTS_DIAGRAM", "{\"slot\":\"s7\",\"description\":\"Valve\",\"maxWords\":1}", "{\"accepted\":[\"valve\"]}");
        long summaryBank = question(bank, bankGroup, "IELTS_SUMMARY_BANK", "{\"slot\":\"b1\"}", "{\"word\":\"W2\"}");
        long sentence = question(bank, null, "IELTS_SENTENCE", "{\"before\":\" The dam was built in\",\"after\":\".\",\"maxWords\":1}", "{\"accepted\":[\"1990\"]}");
        long sentenceAfter = question(bank, null, "IELTS_SENTENCE", "{\"after\":\"is the capital\"}", "{\"accepted\":[\"Paris\"]}");
        long shortAnswer = question(bank, null, "IELTS_SHORT", "{\"question\":\"Who built it?\"}", "{\"accepted\":[\"the Romans\"]}");
        jdbc.update("update questions set prompt = ' ' where id = ?", shortAnswer);
        long shortWithPrompt = question(bank, null, "IELTS_SHORT", "{\"question\":\"Why <b>?\",\"maxWords\":3}", "{\"accepted\":[\"x\"]}");
        jdbc.update("update questions set prompt = 'Read and answer', prompt_html = '<p>Read and answer</p>' where id = ?", shortWithPrompt);
        long unaffected = question(bank, null, "MATCH_OPTIONS", null, "{\"matches\":{\"q1\":\"A\"}}");

        long user = insert("users", Map.of("email", "v70-gap@example.test"));
        long attempt = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 4));
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, '{"text":"Gelato"}', true, 1, 4),
                       (?, ?, '{"blanks":{"1":"stayed","b-2":"since"}}', true, 1, 4),
                       (?, ?, '{"blanks":{"1":" DOG","2":"zebra"}}', false, 0.5, 4),
                       (?, ?, '{"text":"Tom"}', true, 1, 4),
                       (?, ?, '{"word":"w2"}', true, 1, 4),
                       (?, ?, '{"matches":{"q1":"A"}}', true, 1, 4)
                """, attempt, fill, attempt, cloze, attempt, words, attempt, listenForm, attempt, summaryBank, attempt, unaffected);
        jdbc.update("insert into attempt_question_checks (attempt_id, question_id, answer) values (?, ?, '{\"text\":\"blue\"}')", attempt, fillPlain);

        String before = """
                [{"questionId":%d,"answer":{"text":"ice cream"},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"blanks":{"1":"b"}}},
                 {"questionId":%d,"answer":{"text":"Tom"}},
                 {"questionId":%d,"answer":{"matches":{"q1":"A"}}},
                 {"questionId":999999,"answer":{"text":"other"}}]
                """.formatted(fill, wordsDefault, diagram, unaffected);
        String after = """
                [{"questionId":%d,"answer":{"gaps":{"1":"ice cream"}},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"gaps":{"1":"w2"}}},
                 {"questionId":%d,"answer":{"value":"Tom"}},
                 {"questionId":%d,"answer":{"matches":{"q1":"A"}}},
                 {"questionId":999999,"answer":{"text":"other"}}]
                """.formatted(fill, wordsDefault, diagram, unaffected);
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", before, attempt);
        long videoGroup = insert("question_groups", Map.of("bank_id", bank, "title", "Video", "video_youtube_id", "dQw4w9WgXcQ",
                "video_duration_sec", 100));
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) values (?, ?, cast(? as jsonb))", attempt, videoGroup, before);
        jdbc.update("""
                insert into placement_attempts (bank_id, user_id, started_at, time_limit_sec, deadline_at, draft_answers, answers)
                values (?, ?, current_timestamp, 120, current_timestamp + interval '2 minutes', cast(? as jsonb), cast(? as jsonb))
                """, bank, user, before, before);

        migrate("70");

        assertQuestion(fill, null, "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\",\"maxWords\":2}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"ice cream\",\"gelato\"]}}}");
        assertQuestion(fillPlain, null, "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"blue\"]}}}");
        assertQuestion(dictation, "DICTATION", "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"It is.\"]}}}");
        assertQuestion(cloze, null, "CONNECTIVE", "{\"text\":\"I {1} home {b-2} it rained.\",\"scoring\":\"ALL\","
                        + "\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"},{\"id\":\"b-2\",\"mode\":\"TYPE\",\"label\":\"Từ nối\"}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"stayed\"]},\"b-2\":{\"accepted\":[\"because\",\"since\"]}}}");
        assertQuestion(words, null, "", "{\"text\":\"The {1} chased the {2}.\",\"scoring\":\"ALL\","
                        + "\"gaps\":[{\"id\":\"1\",\"mode\":\"BANK\"},{\"id\":\"2\",\"mode\":\"BANK\"}],"
                        + "\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"Cat\"},{\"id\":\"w2\",\"text\":\"mouse\"},{\"id\":\"w3\",\"text\":\" dog\"}],\"reuse\":true}}",
                "{\"gaps\":{\"1\":{\"option\":\"w3\"},\"2\":{\"option\":\"w1\"}}}");
        assertQuestion(wordsDefault, null, "", "{\"text\":\"{1}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"BANK\"}],"
                + "\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"a\"},{\"id\":\"w2\",\"text\":\"b\"}],\"reuse\":false}}", "{\"gaps\":{\"1\":{\"option\":\"w2\"}}}");
        assertQuestion(listenForm, "FORM", "", "{\"slot\":\"s1\",\"mode\":\"TYPE\",\"maxWords\":2}", "{\"accepted\":[\"Tom\"]}");
        assertQuestion(ieltsForm, "FORM", "", "{\"slot\":\"s2\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"Tom\"]}");
        assertQuestion(summary, "SUMMARY", "", "{\"slot\":\"s3\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"dam\"]}");
        assertQuestion(note, "NOTE", "", "{\"slot\":\"s4\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"dam\"]}");
        assertQuestion(table, "TABLE", "", "{\"slot\":\"s5\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"dam\"]}");
        assertQuestion(flow, "FLOWCHART", "", "{\"slot\":\"s6\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"dam\"]}");
        assertQuestion(diagram, "DIAGRAM", "", "{\"slot\":\"s7\",\"mode\":\"TYPE\",\"maxWords\":1,\"description\":\"Valve\"}", "{\"accepted\":[\"valve\"]}");
        assertQuestion(summaryBank, "SUMMARY", "", "{\"slot\":\"b1\",\"mode\":\"BANK\"}", "{\"option\":\"W2\"}");
        assertQuestion(sentence, "SENTENCE", "", "{\"text\":\"The dam was built in {1}.\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\",\"maxWords\":1}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"1990\"]}}}");
        assertQuestion(sentenceAfter, "SENTENCE", "", "{\"text\":\"{1} is the capital\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"Paris\"]}}}");
        assertQuestion(shortAnswer, "SHORT", "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"the Romans\"]}}}");
        assertQuestion(shortWithPrompt, "SHORT", "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\",\"maxWords\":3}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}");
        assertEquals("Who built it?", jdbc.queryForObject("select prompt from questions where id = ?", String.class, shortAnswer));
        assertEquals("Read and answer\nWhy <b>?", jdbc.queryForObject("select prompt from questions where id = ?", String.class, shortWithPrompt));
        assertEquals("<p>Read and answer</p><p>Why &lt;b&gt;?</p>",
                jdbc.queryForObject("select prompt_html from questions where id = ?", String.class, shortWithPrompt));
        assertEquals("MATCH_OPTIONS", jdbc.queryForObject("select type from questions where id = ?", String.class, unaffected));

        assertEquals(json("{\"kind\":\"TEXT\",\"title\":\"T\",\"html\":\"<p>{b1}</p>\",\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"cat\"},"
                + "{\"id\":\"w2\",\"text\":\"dog\"}],\"reuse\":true}}"), json(jdbc.queryForObject("select layout::text from question_groups where id = ?",
                String.class, bankGroup)));
        assertEquals("TEXT", jdbc.queryForObject("select layout->>'kind' from question_groups where id = ?", String.class, layoutGroup));

        String answer = "select answer::text from student_answers where attempt_id = ? and question_id = ?";
        assertAnswer("{\"gaps\":{\"1\":\"Gelato\"}}", answer, attempt, fill);
        assertAnswer("{\"gaps\":{\"1\":\"stayed\",\"b-2\":\"since\"}}", answer, attempt, cloze);
        assertAnswer("{\"gaps\":{\"1\":\"w3\",\"2\":null}}", answer, attempt, words); // chữ không có trong hộp thành null
        assertAnswer("{\"value\":\"Tom\"}", answer, attempt, listenForm);
        assertAnswer("{\"value\":\"w2\"}", answer, attempt, summaryBank);
        assertAnswer("{\"matches\":{\"q1\":\"A\"}}", answer, attempt, unaffected);
        assertAnswer("{\"gaps\":{\"1\":\"blue\"}}", "select answer::text from attempt_question_checks where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from student_exercise_attempts where id = ?", attempt);
        assertAnswer(after, "select answers::text from attempt_video_groups where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from placement_attempts where bank_id = ?", bank);
        assertAnswer(after, "select answers::text from placement_attempts where bank_id = ?", bank);

        var grade = jdbc.queryForMap("select answer_version, is_correct, credit from student_answers where attempt_id = ? and question_id = ?",
                attempt, words);
        assertEquals(4, grade.get("answer_version"));
        assertEquals(false, grade.get("is_correct"));
        assertEquals(0, new BigDecimal("0.5").compareTo((BigDecimal) grade.get("credit")));

        for (String retired : List.of("FILL_TEXT", "WORD_BANK", "CONNECTIVE_CLOZE", "DICTATION", "LISTEN_FORM", "IELTS_SENTENCE", "IELTS_SUMMARY",
                "IELTS_SUMMARY_BANK", "IELTS_NOTE", "IELTS_TABLE", "IELTS_FLOWCHART", "IELTS_FORM", "IELTS_DIAGRAM", "IELTS_SHORT")) {
            assertThrows(DataIntegrityViolationException.class, () -> question(bank, null, retired, null, null), retired);
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update questions set variant = 'UNKNOWN' where id = ?", fill));
        jdbc.update("update questions set variant = 'FLOWCHART' where id = ?", fill);
    }

    @Test
    void migratesAnEmptyDatabase() {
        migrate("70");
        assertEquals(0, jdbc.queryForObject("select count(*) from questions", Integer.class));
    }

    private void expectAbort(String type, String payload, String key) {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target("69").load().migrate();
        long course = new SimpleJdbcInsert(db).withTableName("courses").usingGeneratedKeyColumns("id")
                .usingColumns("slug", "title", "status").executeAndReturnKey(Map.of("slug", "v70-tx", "title", "K", "status", "PUBLISHED")).longValue();
        long level = new SimpleJdbcInsert(db).withTableName("course_levels").usingGeneratedKeyColumns("id")
                .usingColumns("course_id", "code", "title", "status").executeAndReturnKey(Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED")).longValue();
        long topic = new SimpleJdbcInsert(db).withTableName("topics").usingGeneratedKeyColumns("id")
                .usingColumns("level_id", "title", "status").executeAndReturnKey(Map.of("level_id", level, "title", "T", "status", "PUBLISHED")).longValue();
        long bank = new SimpleJdbcInsert(db).withTableName("question_banks").usingGeneratedKeyColumns("id")
                .usingColumns("topic_id", "title", "mode").executeAndReturnKey(Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE")).longValue();
        long ok = db.queryForObject("insert into questions (bank_id, type, prompt, answer_key) values (?, 'FILL_TEXT', 'p', cast('{\"accepted\":[\"a\"]}' as jsonb)) returning id", Long.class, bank);
        db.update("insert into questions (bank_id, type, prompt, payload, answer_key) values (?, ?, 'p', cast(? as jsonb), cast(? as jsonb))",
                bank, type, payload, key);

        assertThrows(FlywayException.class, () -> Flyway.configure().dataSource(ds)
                .locations("classpath:db/migration", "classpath:db/migration-pg").target("70").load().migrate(), type);
        // không còn dấu vết nửa vời: câu hợp lệ chưa đổi kiểu
        assertEquals("FILL_TEXT", db.queryForObject("select type from questions where id = ?", String.class, ok));
    }

    @Test
    void unmigratableDataAbortsTheWholeMigrationAtomically() {
        expectAbort("CONNECTIVE_CLOZE", "{\"text\":\"{a b}\",\"blanks\":[\"a b\"]}", "{\"blanks\":{\"a b\":[\"x\"]}}"); // id sai ký tự
        expectAbort("WORD_BANK", "{\"text\":\"{a.b}\",\"blanks\":[\"a.b\"],\"words\":[\"x\",\"y\"]}", "{\"blanks\":{\"a.b\":\"x\"}}");
        expectAbort("WORD_BANK", "{\"text\":\"{1}\",\"blanks\":[\"1\"],\"words\":[\"x\",\"y\"]}", "{\"blanks\":{\"1\":\"z\"}}"); // đáp án ngoài hộp
        expectAbort("IELTS_NOTE", "{\"slot\":\"a b\"}", "{\"accepted\":[\"x\"]}"); // slot sai ký tự
        expectAbort("IELTS_SUMMARY_BANK", "{\"slot\":\"" + "x".repeat(41) + "\"}", "{\"word\":\"w1\"}");
        expectAbort("LISTEN_FORM", null, "{\"accepted\":[\"x\"]}"); // thiếu slot
    }
}
