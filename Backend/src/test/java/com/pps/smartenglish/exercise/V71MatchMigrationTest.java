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

/** D-202: 8 kiểu ghép cũ thành MATCH, id lựa chọn của MATCH Cách B và GAP_FILL chọn đưa về đúng id, kèm câu trả lời đã lưu ở mọi bảng. */
class V71MatchMigrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String OPTIONS_LAYOUT = "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"ii\",\"text\":\"b\"}],\"reuse\":false}";
    private static final String MAP_LAYOUT = "{\"kind\":\"MAP\",\"assetId\":9,\"options\":[{\"id\":\"P\",\"x\":1,\"y\":2},{\"id\":\"Q\",\"x\":3,\"y\":4}]}";
    private static final String TEXT_LAYOUT = "{\"kind\":\"TEXT\",\"html\":\"<p>{b1}</p>\",\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"cat\"},{\"id\":\"w2\",\"text\":\"dog\"}],\"reuse\":false}}";

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        migrate(dataSource, target);
    }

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
        return insert(db, "question_banks", Map.of("topic_id", topic, "title", "V71", "mode", "PRACTICE"));
    }

    private static long question(JdbcTemplate db, long bank, Long group, String type, String payload, String key) {
        return db.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, ?, ?, cast(? as jsonb), cast(? as jsonb), 4) returning id
                """, Long.class, bank, group, type, type, payload, key);
    }

    private static long group(JdbcTemplate db, long bank, String layout) {
        return db.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', cast(? as jsonb)) returning id", Long.class, bank, layout);
    }

    private static JsonNode json(String value) {
        try {
            return value == null ? null : JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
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

    private void assertAnswer(String expected, String sql, Object... args) {
        assertEquals(json(expected), json(jdbc.queryForObject(sql, String.class, args)));
    }

    @Test
    void migratesEachLegacyTypeAndAllStoredAnswerShapesPreservingScores() {
        migrate("70");
        long bank = bank(jdbc, "v71-match");
        long options = group(jdbc, bank, OPTIONS_LAYOUT);
        long map = group(jdbc, bank, MAP_LAYOUT);
        long text = group(jdbc, bank, TEXT_LAYOUT);

        long matchOptions = question(jdbc, bank, null, "MATCH_OPTIONS", "{\"items\":[{\"id\":\"i1\",\"text\":\"x\"}],\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}],\"scoring\":\"ALL\"}",
                "{\"matches\":{\"i1\":\"A\"}}");
        long connective = question(jdbc, bank, null, "CONNECTIVE_MATCH", "{\"left\":[{\"id\":\"l1\",\"text\":\"It rained\"},{\"id\":\"l2\",\"text\":\"He studied\"}],"
                + "\"right\":[{\"id\":\"r1\",\"text\":\"so\"},{\"id\":\"r2\",\"text\":\"because\"}]}", "{\"pairs\":{\"l1\":\"r1\",\"l2\":\"r2\"}}");
        long connectiveTagged = question(jdbc, bank, null, "CONNECTIVE_MATCH", "{\"left\":[{\"id\":\"l1\",\"text\":\"x\"}],\"right\":[{\"id\":\"r1\",\"text\":\"y\"}]}",
                "{\"pairs\":{\"l1\":\"r1\"}}");
        jdbc.update("update questions set topic_tags = array['CONNECTIVE','GRAMMAR']::varchar[] where id = ?", connectiveTagged);
        long info = question(jdbc, bank, options, "IELTS_MATCH_INFO", "{\"statement\":\"S1\"}", "{\"option\":\" a \"}");
        long headings = question(jdbc, bank, options, "IELTS_MATCH_HEADINGS", "{\"paragraph\":\"Paragraph B\"}", "{\"option\":\"II\"}");
        long features = question(jdbc, bank, options, "IELTS_MATCH_FEATURES", "{\"statement\":\"S3\"}", "{\"option\":\"ii\"}");
        long endings = question(jdbc, bank, options, "IELTS_MATCH_ENDINGS", "{\"stem\":\"He said\"}", "{\"option\":\"A\"}");
        long matching = question(jdbc, bank, options, "IELTS_MATCHING", "{\"statement\":\"S5\"}", "{\"option\":\"a\"}");
        long label = question(jdbc, bank, map, "IELTS_MAP", "{\"label\":\"Café\"}", "{\"option\":\"q\"}");

        long selectA = question(jdbc, bank, null, "GAP_FILL", "{\"text\":\"{1} and {2} and {3}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]},"
                + "{\"id\":\"2\",\"mode\":\"TYPE\"},{\"id\":\"3\",\"mode\":\"BANK\"}],\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"x\"},{\"id\":\"w2\",\"text\":\"y\"}]}}",
                "{\"gaps\":{\"1\":{\"option\":\"b\"},\"2\":{\"accepted\":[\"x\"]},\"3\":{\"option\":\" W2\"}}}");
        long selectB = question(jdbc, bank, null, "GAP_FILL", "{\"slot\":\"s1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}", "{\"option\":\"a\"}");
        long bankB = question(jdbc, bank, text, "GAP_FILL", "{\"slot\":\"b1\",\"mode\":\"BANK\"}", "{\"option\":\"W1\"}");
        long typed = question(jdbc, bank, null, "GAP_FILL", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}");

        long user = insert(jdbc, "users", Map.of("email", "v71-match@example.test"));
        long attempt = insert(jdbc, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 4));
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, '{"option":"a"}', false, 0, 4),
                       (?, ?, '{"option":"zzz"}', false, 0, 4),
                       (?, ?, '{"pairs":{"l1":"r1","l2":"r2"}}', true, 1, 4),
                       (?, ?, '{"matches":{"i1":"A"}}', true, 1, 4),
                       (?, ?, '{"gaps":{"1":" B","2":"x","3":"w2"}}', true, 1, 4),
                       (?, ?, '{"value":"A"}', true, 1, 4),
                       (?, ?, '{"value":"w1"}', true, 1, 4),
                       (?, ?, '{"gaps":{"1":"x"}}', true, 1, 4)
                """, attempt, info, attempt, label, attempt, connective, attempt, matchOptions, attempt, selectA, attempt, selectB, attempt, bankB, attempt, typed);
        jdbc.update("insert into attempt_question_checks (attempt_id, question_id, answer) values (?, ?, '{\"option\":\"II\"}')", attempt, headings);

        String before = """
                [{"questionId":%d,"answer":{"option":"A"},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"pairs":{"l1":"r1"}}},
                 {"questionId":%d,"answer":{"gaps":{"1":"a"}}},
                 {"questionId":%d,"answer":{"matches":{"i1":"A"}}},
                 {"questionId":999999,"answer":{"option":"other"}}]
                """.formatted(endings, connective, selectA, matchOptions);
        String after = """
                [{"questionId":%d,"answer":{"value":"A"},"timeSpentMs":25},
                 {"questionId":%d,"answer":{"matches":{"l1":"r1"}}},
                 {"questionId":%d,"answer":{"gaps":{"1":"A"}}},
                 {"questionId":%d,"answer":{"matches":{"i1":"A"}}},
                 {"questionId":999999,"answer":{"option":"other"}}]
                """.formatted(endings, connective, selectA, matchOptions);
        jdbc.update("update student_exercise_attempts set draft_answers = cast(? as jsonb) where id = ?", before, attempt);
        long videoGroup = insert(jdbc, "question_groups", Map.of("bank_id", bank, "title", "Video", "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 100));
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) values (?, ?, cast(? as jsonb))", attempt, videoGroup, before);
        jdbc.update("""
                insert into placement_attempts (bank_id, user_id, started_at, time_limit_sec, deadline_at, draft_answers, answers)
                values (?, ?, current_timestamp, 120, current_timestamp + interval '2 minutes', cast(? as jsonb), cast(? as jsonb))
                """, bank, user, before, before);

        migrate("71");

        assertQuestion(matchOptions, "MATCH", null, "", "{\"items\":[{\"id\":\"i1\",\"text\":\"x\"}],\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}],\"scoring\":\"ALL\"}",
                "{\"matches\":{\"i1\":\"A\"}}");
        assertQuestion(connective, "MATCH", null, "CONNECTIVE", "{\"items\":[{\"id\":\"l1\",\"text\":\"It rained\"},{\"id\":\"l2\",\"text\":\"He studied\"}],"
                + "\"options\":[{\"id\":\"r1\",\"text\":\"so\"},{\"id\":\"r2\",\"text\":\"because\"}],\"scoring\":\"ALL\",\"display\":\"LINES\"}", "{\"matches\":{\"l1\":\"r1\",\"l2\":\"r2\"}}");
        assertQuestion(connectiveTagged, "MATCH", null, "CONNECTIVE,GRAMMAR", "{\"items\":[{\"id\":\"l1\",\"text\":\"x\"}],\"options\":[{\"id\":\"r1\",\"text\":\"y\"}],\"scoring\":\"ALL\",\"display\":\"LINES\"}",
                "{\"matches\":{\"l1\":\"r1\"}}");
        assertQuestion(info, "MATCH", "MATCH_INFO", "", "{\"item\":\"S1\"}", "{\"option\":\"A\"}");
        assertQuestion(headings, "MATCH", "MATCH_HEADINGS", "", "{\"item\":\"Paragraph B\"}", "{\"option\":\"ii\"}");
        assertQuestion(features, "MATCH", "MATCH_FEATURES", "", "{\"item\":\"S3\"}", "{\"option\":\"ii\"}");
        assertQuestion(endings, "MATCH", "MATCH_ENDINGS", "", "{\"item\":\"He said\"}", "{\"option\":\"A\"}");
        assertQuestion(matching, "MATCH", "MATCHING", "", "{\"item\":\"S5\"}", "{\"option\":\"A\"}");
        assertQuestion(label, "MATCH", "MAP", "", "{\"item\":\"Café\"}", "{\"option\":\"Q\"}");
        assertQuestion(selectA, "GAP_FILL", null, "", "{\"text\":\"{1} and {2} and {3}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]},"
                + "{\"id\":\"2\",\"mode\":\"TYPE\"},{\"id\":\"3\",\"mode\":\"BANK\"}],\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"x\"},{\"id\":\"w2\",\"text\":\"y\"}]}}",
                "{\"gaps\":{\"1\":{\"option\":\"B\"},\"2\":{\"accepted\":[\"x\"]},\"3\":{\"option\":\"w2\"}}}");
        assertQuestion(selectB, "GAP_FILL", null, "", "{\"slot\":\"s1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}", "{\"option\":\"A\"}");
        assertQuestion(bankB, "GAP_FILL", null, "", "{\"slot\":\"b1\",\"mode\":\"BANK\"}", "{\"option\":\"w1\"}");
        assertQuestion(typed, "GAP_FILL", null, "", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", "{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}");

        assertEquals(json("{\"kind\":\"MAP\",\"assetId\":9,\"points\":[{\"id\":\"P\",\"x\":1,\"y\":2},{\"id\":\"Q\",\"x\":3,\"y\":4}]}"),
                json(jdbc.queryForObject("select layout::text from question_groups where id = ?", String.class, map)));
        assertEquals(json(OPTIONS_LAYOUT), json(jdbc.queryForObject("select layout::text from question_groups where id = ?", String.class, options)));
        assertEquals(json(TEXT_LAYOUT), json(jdbc.queryForObject("select layout::text from question_groups where id = ?", String.class, text)));

        String answer = "select answer::text from student_answers where attempt_id = ? and question_id = ?";
        assertAnswer("{\"value\":\"A\"}", answer, attempt, info);
        assertAnswer("{\"value\":\"zzz\"}", answer, attempt, label); // không khớp id nào thì giữ nguyên
        assertAnswer("{\"matches\":{\"l1\":\"r1\",\"l2\":\"r2\"}}", answer, attempt, connective);
        assertAnswer("{\"matches\":{\"i1\":\"A\"}}", answer, attempt, matchOptions);
        assertAnswer("{\"gaps\":{\"1\":\"B\",\"2\":\"x\",\"3\":\"w2\"}}", answer, attempt, selectA);
        assertAnswer("{\"value\":\"A\"}", answer, attempt, selectB);
        assertAnswer("{\"value\":\"w1\"}", answer, attempt, bankB);
        assertAnswer("{\"gaps\":{\"1\":\"x\"}}", answer, attempt, typed);
        assertAnswer("{\"value\":\"ii\"}", "select answer::text from attempt_question_checks where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from student_exercise_attempts where id = ?", attempt);
        assertAnswer(after, "select answers::text from attempt_video_groups where attempt_id = ?", attempt);
        assertAnswer(after, "select draft_answers::text from placement_attempts where bank_id = ?", bank);
        assertAnswer(after, "select answers::text from placement_attempts where bank_id = ?", bank);

        var grade = jdbc.queryForMap("select answer_version, is_correct, credit from student_answers where attempt_id = ? and question_id = ?", attempt, connective);
        assertEquals(4, grade.get("answer_version"));
        assertEquals(true, grade.get("is_correct"));
        assertEquals(0, BigDecimal.ONE.compareTo((BigDecimal) grade.get("credit")));

        for (String retired : List.of("MATCH_OPTIONS", "CONNECTIVE_MATCH", "IELTS_MATCH_INFO", "IELTS_MATCH_HEADINGS", "IELTS_MATCH_FEATURES",
                "IELTS_MATCH_ENDINGS", "IELTS_MATCHING", "IELTS_MAP")) {
            assertThrows(DataIntegrityViolationException.class, () -> question(jdbc, bank, null, retired, null, null), retired);
        }
        question(jdbc, bank, null, "MATCH", null, null);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update questions set variant = 'UNKNOWN' where id = ?", info));
        jdbc.update("update questions set variant = 'MATCHING' where id = ?", info);
    }

    @Test
    void migratesAnEmptyDatabase() {
        migrate("71");
        assertEquals(0, jdbc.queryForObject("select count(*) from questions", Integer.class));
    }

    /** setup nhận (db, bank) và chèn dữ liệu không đổi được; V71 phải dừng và không để dấu vết nửa vời. */
    private void expectAbort(String label, java.util.function.BiConsumer<JdbcTemplate, Long> setup) {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        migrate(ds, "70");
        long bank = bank(db, "v71-tx");
        long ok = question(db, bank, null, "MATCH_OPTIONS", null, null);
        setup.accept(db, bank);
        assertThrows(FlywayException.class, () -> migrate(ds, "71"), label);
        assertEquals("MATCH_OPTIONS", db.queryForObject("select type from questions where id = ?", String.class, ok));
    }

    @Test
    void unmigratableKeysAbortTheWholeMigrationAtomically() {
        expectAbort("khóa IELTS không có trong bố cục", (db, bank) ->
                question(db, bank, group(db, bank, OPTIONS_LAYOUT), "IELTS_MATCH_INFO", "{\"statement\":\"s\"}", "{\"option\":\"zzz\"}"));
        expectAbort("IELTS không có nhóm", (db, bank) -> question(db, bank, null, "IELTS_MATCH_INFO", "{\"statement\":\"s\"}", "{\"option\":\"A\"}"));
        expectAbort("mơ hồ: hai id chỉ khác hoa thường", (db, bank) -> question(db, bank, group(db, bank,
                "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"a\",\"text\":\"x\"},{\"id\":\"A\",\"text\":\"y\"}]}"), "IELTS_MATCH_INFO", "{\"statement\":\"s\"}", "{\"option\":\" a\"}"));
        expectAbort("chỗ trống chọn trong danh sách", (db, bank) -> question(db, bank, null, "GAP_FILL",
                "{\"text\":\"{1}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}]}",
                "{\"gaps\":{\"1\":{\"option\":\"C\"}}}"));
        expectAbort("hộp từ Cách B thiếu trong bố cục", (db, bank) -> question(db, bank, group(db, bank, "{\"kind\":\"TEXT\",\"html\":\"<p>{b1}</p>\"}"), "GAP_FILL",
                "{\"slot\":\"b1\",\"mode\":\"BANK\"}", "{\"option\":\"w1\"}"));
    }

    @Test
    void ambiguousExactIdIsKeptButStoredAnswerThatMatchesSeveralIsLeftAlone() {
        migrate("70");
        long bank = bank(jdbc, "v71-amb");
        long g = group(jdbc, bank, "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"a\",\"text\":\"x\"},{\"id\":\"A\",\"text\":\"y\"}]}");
        long q = question(jdbc, bank, g, "IELTS_MATCH_INFO", "{\"statement\":\"s\"}", "{\"option\":\"A\"}"); // đúng nguyên văn một id: giữ
        long user = insert(jdbc, "users", Map.of("email", "v71-amb@example.test"));
        long attempt = insert(jdbc, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        jdbc.update("insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version) values (?, ?, '{\"option\":\" a\"}', false, 0, 4)",
                attempt, q);
        migrate("71");
        assertQuestion(q, "MATCH", "MATCH_INFO", "", "{\"item\":\"s\"}", "{\"option\":\"A\"}");
        assertAnswer("{\"value\":\" a\"}", "select answer::text from student_answers where attempt_id = ?", attempt);
    }
}
