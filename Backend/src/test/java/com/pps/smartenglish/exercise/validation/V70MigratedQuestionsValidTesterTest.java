package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.support.TestPostgres;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202: câu cũ hợp lệ theo validator cũ, sau V70 phải qua được GapFillValidator (CMS mở ra sửa và lưu lại được),
 * và V70 không làm mất dữ liệu ngoài phạm vi đổi (thẻ chủ đề đã có).
 */
class V70MigratedQuestionsValidTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private final QuestionValidators validators = new QuestionValidators(List.of(new GapFillValidator()));
    private long bank;

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg")
                .target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private void setUp() {
        migrate("69");
        long course = insert("courses", Map.of("slug", "v70-valid", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
    }

    private long question(String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, type, prompt, payload, answer_key) values (?, ?, 'p', cast(? as jsonb), cast(? as jsonb)) returning id
                """, Long.class, bank, type, payload, key);
    }

    private void assertValid(long id) {
        var r = jdbc.queryForMap("select type, variant, payload::text as payload, answer_key::text as k from questions where id = ?", id);
        var draft = new QuestionDraft(json(r.get("payload")), json(r.get("k")), List.of(), (String) r.get("variant"), List.of());
        assertDoesNotThrow(() -> validators.validate(QuestionType.valueOf((String) r.get("type")), draft, Set.of()),
                r.get("variant") + " " + r.get("payload") + " / " + r.get("k"));
    }

    @Test
    void everyLegacyShapeMigratesToAValidGapFill() {
        setUp();
        List<Long> ids = List.of(
                question("FILL_TEXT", null, "{\"accepted\":[\"blue\"]}"),
                question("FILL_TEXT", "{\"maxWords\":2}", "{\"accepted\":[\"ice cream\"]}"),
                question("DICTATION", null, "{\"accepted\":[\"It is here.\"]}"),
                question("CONNECTIVE_CLOZE", "{\"text\":\"I {1} home {b-2} it rained.\",\"blanks\":[\"1\",\"b-2\"],\"labels\":{\"1\":\"Động từ\"}}",
                        "{\"blanks\":{\"1\":[\"stayed\"],\"b-2\":[\"because\"]}}"),
                question("WORD_BANK", "{\"text\":\"The {1} and {2}.\",\"blanks\":[\"1\",\"2\"],\"words\":[\"Cat\",\"dog\"],\"allowReuse\":true}",
                        "{\"blanks\":{\"1\":\"cat\",\"2\":\"CAT\"}}"),
                question("WORD_BANK", "{\"text\":\"{1}\",\"blanks\":[\"1\"],\"words\":[\"a\",\"b\"],\"scoring\":\"ALL\"}", "{\"blanks\":{\"1\":\"b\"}}"),
                question("LISTEN_FORM", "{\"slot\":\"s1\",\"maxWords\":2}", "{\"accepted\":[\"Tom\"]}"),
                question("IELTS_SUMMARY", "{\"slot\":\"s2\"}", "{\"accepted\":[\"dam\"]}"),
                question("IELTS_NOTE", "{\"slot\":\"s3\"}", "{\"accepted\":[\"dam\"]}"),
                question("IELTS_TABLE", "{\"slot\":\"s4\"}", "{\"accepted\":[\"dam\"]}"),
                question("IELTS_FLOWCHART", "{\"slot\":\"s5\"}", "{\"accepted\":[\"dam\"]}"),
                question("IELTS_FORM", "{\"slot\":\"s6\"}", "{\"accepted\":[\"dam\"]}"),
                question("IELTS_DIAGRAM", "{\"slot\":\"s7\",\"description\":\"Valve\",\"maxWords\":1}", "{\"accepted\":[\"valve\"]}"),
                question("IELTS_SUMMARY_BANK", "{\"slot\":\"s8\"}", "{\"word\":\"w1\"}"),
                question("IELTS_SENTENCE", "{\"before\":\"The dam was built in\",\"after\":\", before the war.\",\"maxWords\":1}",
                        "{\"accepted\":[\"1990\"]}"),
                question("IELTS_SENTENCE", "{\"before\":\"Paris is\"}", "{\"accepted\":[\"big\"]}"),
                question("IELTS_SHORT", "{\"question\":\"Who built it?\",\"maxWords\":3}", "{\"accepted\":[\"the Romans\"]}"));

        migrate("70");

        ids.forEach(this::assertValid);
    }

    /** IELTS_SENTENCE cũ cho before/after là chữ tự do; dấu ngoặc nhọn trong đó sau V70 thành một chỗ trống không có đáp án. */
    @Test
    void sentenceTextWithBracesStaysASingleGap() {
        setUp();
        long id = question("IELTS_SENTENCE", "{\"before\":\"Use the set {a} to write\",\"after\":\"words.\"}", "{\"accepted\":[\"two\"]}");

        migrate("70");

        assertValid(id);
    }

    /** CMS cho gắn thẻ chủ đề từ V69; V70 thêm CONNECTIVE cho câu điền từ nối, không được xóa thẻ đã có. */
    @Test
    void connectiveClozeKeepsExistingTopicTags() {
        setUp();
        long id = question("CONNECTIVE_CLOZE", "{\"text\":\"{1}\",\"blanks\":[\"1\"]}", "{\"blanks\":{\"1\":[\"and\"]}}");
        jdbc.update("update questions set topic_tags = ARRAY['GRAMMAR'] where id = ?", id);

        migrate("70");

        var tags = Arrays.asList((Object[]) jdbc.queryForObject("select topic_tags from questions where id = ?",
                (rs, i) -> rs.getArray(1).getArray(), id));
        assertTrue(tags.contains("CONNECTIVE"), tags.toString());
        assertTrue(tags.contains("GRAMMAR"), tags.toString());
        assertEquals(2, tags.size());
    }

    private static JsonNode json(Object value) {
        try {
            return value == null ? null : JSON.readTree((String) value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
