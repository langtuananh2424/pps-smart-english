package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.support.TestPostgres;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202: câu trả lời đã chấm bằng grader cũ, sau V70 chấm lại bằng GapFillGrader phải ra đúng is_correct và credit cũ.
 * Điểm "cũ" ghi tay theo luật của grader đã xóa (TextAnswerGrader, ClozeGrader = ALL, WordBankGrader + PartialScoring, PickGrader "word").
 */
class V70GradeEquivalenceTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private final GraderRegistry registry = new GraderRegistry(List.of(new GapFillGrader()));
    private long bank;
    private long user;

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg")
                .target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private long question(String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, 'p', cast(? as jsonb), cast(? as jsonb), 3) returning id
                """, Long.class, bank, type, payload, key);
    }

    /** Một lượt cho mỗi câu trả lời (student_answers duy nhất theo lượt + câu). */
    private void graded(long question, String answer, String oldCredit) {
        long attempt = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 1));
        BigDecimal credit = new BigDecimal(oldCredit);
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, cast(? as jsonb), ?, ?, 3)
                """, attempt, question, answer, credit.compareTo(BigDecimal.ONE) == 0, credit);
    }

    @Test
    void regradingMigratedAnswersGivesTheOldResult() {
        migrate("69");
        long course = insert("courses", Map.of("slug", "v70-eq", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        user = insert("users", Map.of("email", "v70-eq@example.test"));

        long fill = question("FILL_TEXT", "{\"maxWords\":2}", "{\"accepted\":[\"ice cream\",\"gelato\"]}");
        graded(fill, "{\"text\":\"Gelato\"}", "1");
        graded(fill, "{\"text\":\"  ICE   cream.\"}", "1");
        graded(fill, "{\"text\":\"the ice cream\"}", "0"); // vượt maxWords
        graded(fill, "{\"text\":5}", "0");
        graded(question("FILL_TEXT", null, "{\"accepted\":[\"a, b\"]}"), "{\"text\":\"a b\"}", "0"); // FILL_TEXT giữ dấu giữa câu

        long dictation = question("DICTATION", null, "{\"accepted\":[\"It is, here.\"]}");
        graded(dictation, "{\"text\":\"it is here\"}", "1"); // chép chính tả bỏ mọi dấu câu
        graded(dictation, "{\"text\":\"it is not here\"}", "0");

        long cloze = question("CONNECTIVE_CLOZE", "{\"text\":\"I {1} home {b-2} it rained.\",\"blanks\":[\"1\",\"b-2\"]}",
                "{\"blanks\":{\"1\":[\"stayed\"],\"b-2\":[\"because\",\"since\"]}}");
        graded(cloze, "{\"blanks\":{\"1\":\"Stayed\",\"b-2\":\"since.\"}}", "1");
        graded(cloze, "{\"blanks\":{\"1\":\"stayed\",\"b-2\":\"and\"}}", "0"); // cloze cũ: đúng hết mới có điểm
        graded(cloze, "{\"blanks\":{\"1\":\"stayed\"}}", "0");

        long words = question("WORD_BANK", "{\"text\":\"The {1} chased the {2}.\",\"blanks\":[\"1\",\"2\"],\"words\":[\"Cat\",\"mouse\",\" dog\"]}",
                "{\"blanks\":{\"1\":\"dog \",\"2\":\"CAT\"}}");
        graded(words, "{\"blanks\":{\"1\":\"dog\",\"2\":\"cat\"}}", "1");
        graded(words, "{\"blanks\":{\"1\":\" DOG\",\"2\":\"zebra\"}}", "0.5");
        graded(words, "{\"blanks\":{\"1\":\"cat\",\"2\":\"dog\"}}", "0");
        graded(words, "{\"blanks\":{\"1\":\"\\tdog\\n\"}}", "0.5"); // thiếu chỗ 2: 1 ÷ 2
        long wordsAll = question("WORD_BANK", "{\"text\":\"{1} {2}\",\"blanks\":[\"1\",\"2\"],\"words\":[\"a\",\"b\"],\"scoring\":\"ALL\"}",
                "{\"blanks\":{\"1\":\"a\",\"2\":\"b\"}}");
        graded(wordsAll, "{\"blanks\":{\"1\":\"a\",\"2\":\"a\"}}", "0");
        graded(wordsAll, "{\"blanks\":{\"1\":\"A\",\"2\":\"B\"}}", "1");
        // chữ có dấu khác hoa thường: chuẩn so trong SQL (lower) phải khớp Java toLowerCase(Locale.ROOT)
        long viet = question("WORD_BANK", "{\"text\":\"{1}\",\"blanks\":[\"1\"],\"words\":[\"Đà Nẵng\",\"Huế\"]}",
                "{\"blanks\":{\"1\":\"ĐÀ NẴNG\"}}");
        graded(viet, "{\"blanks\":{\"1\":\"đà nẵng\"}}", "1");
        graded(viet, "{\"blanks\":{\"1\":\"HUẾ\"}}", "0");

        long summaryBank = question("IELTS_SUMMARY_BANK", "{\"slot\":\"b1\"}", "{\"word\":\"w2\"}"); // V71: id lựa chọn so nguyên văn, khóa hoa/thường khác do V71MatchMigrationTest lo
        graded(summaryBank, "{\"word\":\"w2\"}", "1");
        graded(summaryBank, "{\"word\":\"w1\"}", "0");

        graded(question("LISTEN_FORM", "{\"slot\":\"s1\",\"maxWords\":2}", "{\"accepted\":[\"Tom\"]}"), "{\"text\":\"tom.\"}", "1");
        long sentence = question("IELTS_SENTENCE", "{\"before\":\"Built in\",\"after\":\".\",\"maxWords\":1}", "{\"accepted\":[\"1990\"]}");
        graded(sentence, "{\"text\":\"1990\"}", "1");
        graded(sentence, "{\"text\":\"in 1990\"}", "0");
        graded(question("IELTS_SHORT", "{\"question\":\"Who?\"}", "{\"accepted\":[\"the Romans\"]}"), "{\"text\":\"The Romans\"}", "1");
        graded(question("IELTS_DIAGRAM", "{\"slot\":\"p1\",\"description\":\"d\"}", "{\"accepted\":[\"valve\"]}"), "{\"text\":\"Valve\"}", "1");
        for (String type : List.of("IELTS_SUMMARY", "IELTS_NOTE", "IELTS_TABLE", "IELTS_FLOWCHART", "IELTS_FORM")) {
            long q = question(type, "{\"slot\":\"s9\"}", "{\"accepted\":[\"dam\"]}");
            graded(q, "{\"text\":\"Dam\"}", "1");
            graded(q, "{\"text\":\"a, dam\"}", "0");
        }

        migrate("70");

        var rows = jdbc.queryForList("""
                select q.type, q.variant, q.payload::text as payload, q.answer_key::text as answer_key, a.answer::text as answer,
                       a.is_correct, a.credit
                from student_answers a join questions q on q.id = a.question_id order by a.id
                """);
        assertEquals(35, rows.size());
        for (var r : rows) {
            var input = new GradingInput(json(r.get("answer_key")), Set.of(), json(r.get("payload")), (String) r.get("variant"));
            BigDecimal credit = registry.credit(QuestionType.valueOf((String) r.get("type")), input, json(r.get("answer")));
            String where = r.get("variant") + " " + r.get("payload") + " / " + r.get("answer");
            assertEquals(0, ((BigDecimal) r.get("credit")).compareTo(credit), where + " credit " + credit);
            assertEquals(r.get("is_correct"), Credit.isFull(credit), where);
        }
    }

    private static JsonNode json(Object value) {
        try {
            return value == null ? null : JSON.readTree((String) value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
