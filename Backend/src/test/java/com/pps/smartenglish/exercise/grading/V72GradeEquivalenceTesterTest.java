package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.support.TestPostgres;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202: câu trả lời đã chấm bằng grader cũ (BuildGrader, LetterOrderGrader, IdentifyGrader, SpotFixGrader), sau V72 chấm lại bằng
 * OrderGrader, PickInTextGrader, FixErrorGrader phải ra đúng is_correct và credit cũ. Điểm "cũ" ghi tay theo luật của grader đã xóa.
 * Khác biệt có chủ đích: ORDER so chữ nên hai khối trùng chữ đổi chỗ thì từ sai thành đúng (ca riêng bên dưới).
 */
class V72GradeEquivalenceTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private final GraderRegistry registry = new GraderRegistry(List.of(new OrderGrader(), new PickInTextGrader(), new FixErrorGrader()));
    private long bank;
    private long user;

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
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
        migrate("71");
        long course = insert("courses", Map.of("slug", "v72-eq", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        user = insert("users", Map.of("email", "v72-eq@example.test"));

        long build = question("GRAMMAR_BUILD", "{\"blocks\":[{\"id\":\"b2\",\"text\":\"was built\"},{\"id\":\"b1\",\"text\":\"The bridge\"},{\"id\":\"b3\",\"text\":\"by workers\"}]}",
                "{\"order\":[\"b1\",\"b2\",\"b3\"]}");
        graded(build, "{\"order\":[\"b1\",\"b2\",\"b3\"]}", "1");
        graded(build, "{\"order\":[\"b3\",\"b2\",\"b1\"]}", "0");
        graded(build, "{\"order\":[\"b1\",\"b2\"]}", "0"); // thiếu khối
        graded(build, "{\"order\":[\"b1\",\"b2\",\"b2\"]}", "0"); // lặp khối
        graded(build, "{\"order\":[\"B1\",\"b2\",\"b3\"]}", "0"); // id so nguyên văn
        graded(build, "{\"order\":\"b1b2b3\"}", "0");

        long letters = question("LETTER_ORDER", "{\"letters\":[{\"id\":\"x1\",\"ch\":\"t\"},{\"id\":\"x2\",\"ch\":\"C\"},{\"id\":\"x3\",\"ch\":\"a\"}]}", "{\"word\":\"Cat\"}");
        graded(letters, "{\"order\":[\"x2\",\"x3\",\"x1\"]}", "1");
        graded(letters, "{\"order\":[\"x1\",\"x2\",\"x3\"]}", "0");
        graded(letters, "{\"order\":[\"x2\",\"x2\",\"x1\"]}", "0");
        graded(letters, "{\"order\":[\"x2\",\"x3\"]}", "0");

        long identify = question("GRAMMAR_IDENTIFY", "{\"tokens\":[\"a\",\"b\",\"c\",\"d\"]}",
                "{\"spans\":[{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"},{\"start\":2,\"end\":3,\"element\":\"INVERSION\"}]}");
        graded(identify, "{\"spans\":[{\"start\":2,\"end\":3,\"element\":\"INVERSION\"},{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"}]}", "1");
        graded(identify, "{\"spans\":[{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"}]}", "0.5");
        graded(identify, "{\"spans\":[{\"start\":0,\"end\":1,\"element\":\"PASSIVE\"},{\"start\":2,\"end\":3,\"element\":\"INVERSION\"},{\"start\":1,\"end\":2,\"element\":\"PASSIVE\"}]}", "0.67");
        graded(identify, "{\"spans\":[{\"start\":0,\"end\":1}]}", "0"); // thiếu element
        graded(identify, "{\"spans\":\"x\"}", "0");

        long fix = question("GRAMMAR_SPOT_FIX", "{\"tokens\":[\"The\",\"letter\",\"was\",\"write\"]}", "{\"position\":3,\"corrections\":[\"written\"]}");
        graded(fix, "{\"position\":3,\"correction\":\" Written. \"}", "1");
        graded(fix, "{\"position\":2,\"correction\":\"written\"}", "0");
        graded(fix, "{\"position\":3,\"correction\":\"wrote\"}", "0");

        migrate("72");

        var rows = jdbc.queryForList("""
                select q.type, q.payload::text as payload, q.answer_key::text as answer_key, a.answer::text as answer, a.is_correct, a.credit
                from student_answers a join questions q on q.id = a.question_id order by a.id
                """);
        assertEquals(18, rows.size());
        for (var r : rows) {
            BigDecimal credit = regrade(r);
            String where = r.get("type") + " " + r.get("payload") + " / " + r.get("answer");
            assertEquals(0, ((BigDecimal) r.get("credit")).setScale(2, RoundingMode.HALF_UP).compareTo(credit.setScale(2, RoundingMode.HALF_UP)), where + " credit " + credit);
            assertEquals(r.get("is_correct"), Credit.isFull(credit), where);
        }
    }

    private BigDecimal regrade(Map<String, Object> r) {
        var input = new GradingInput(json(r.get("answer_key")), Set.of(), json(r.get("payload")), null);
        return registry.credit(QuestionType.valueOf((String) r.get("type")), input, json(r.get("answer")));
    }

    /** Khối trùng chữ: cũ chấm theo id nên đổi chỗ là sai, mới chấm theo chữ nên đúng. Id lạ vẫn sai. */
    @Test
    void swappingBlocksWithTheSameTextWasWrongAndIsNowCorrect() {
        migrate("71");
        long course = insert("courses", Map.of("slug", "v72-eq2", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        user = insert("users", Map.of("email", "v72-eq2@example.test"));
        long q = question("GRAMMAR_BUILD", "{\"blocks\":[{\"id\":\"b1\",\"text\":\"very\"},{\"id\":\"b2\",\"text\":\"very\"},{\"id\":\"b3\",\"text\":\"good\"}]}",
                "{\"order\":[\"b1\",\"b2\",\"b3\"]}");
        graded(q, "{\"order\":[\"b2\",\"b1\",\"b3\"]}", "0");
        graded(q, "{\"order\":[\"b2\",\"b9\",\"b3\"]}", "0");
        migrate("72");
        var rows = jdbc.queryForList("""
                select q.type, q.payload::text as payload, q.answer_key::text as answer_key, a.answer::text as answer
                from student_answers a join questions q on q.id = a.question_id order by a.id
                """);
        assertEquals(0, regrade(rows.get(0)).compareTo(BigDecimal.ONE));
        assertEquals(0, regrade(rows.get(1)).compareTo(BigDecimal.ZERO));
    }

    private static JsonNode json(Object value) {
        try {
            return value == null ? null : JSON.readTree((String) value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
