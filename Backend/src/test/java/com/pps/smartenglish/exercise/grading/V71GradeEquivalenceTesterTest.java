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
 * Tester D-202: câu trả lời đã chấm bằng grader cũ, sau V71 chấm lại bằng MatchGrader/GapFillGrader phải ra đúng is_correct và credit cũ.
 * Điểm "cũ" ghi tay theo luật của grader đã xóa (MatchGrader pairs, MatchOptionsGrader + PartialScoring, PickGrader "option" trim + hoa thường)
 * và của GapFillGrader trước PR 4 (id lựa chọn trim + hoa thường).
 */
class V71GradeEquivalenceTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private final GraderRegistry registry = new GraderRegistry(List.of(new MatchGrader(), new GapFillGrader()));
    private long bank;
    private long user;

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private long question(Long group, String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key, answer_version)
                values (?, ?, ?, 'p', cast(? as jsonb), cast(? as jsonb), 3) returning id
                """, Long.class, bank, group, type, payload, key);
    }

    private long group(String layout) {
        return jdbc.queryForObject("insert into question_groups (bank_id, title, layout) values (?, 'G', cast(? as jsonb)) returning id", Long.class, bank, layout);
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
        migrate("70");
        long course = insert("courses", Map.of("slug", "v71-eq", "title", "K", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
        user = insert("users", Map.of("email", "v71-eq@example.test"));
        long options = group("{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"i\",\"text\":\"a\"},{\"id\":\"IV\",\"text\":\"b\"}]}");
        long map = group("{\"kind\":\"MAP\",\"assetId\":1,\"options\":[{\"id\":\"P\",\"x\":1,\"y\":1},{\"id\":\"Q\",\"x\":2,\"y\":2}]}");
        long bankGroup = group("{\"kind\":\"TEXT\",\"html\":\"{b1}\",\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"a\"},{\"id\":\"w2\",\"text\":\"b\"}]}}");

        long connective = question(null, "CONNECTIVE_MATCH", "{\"left\":[{\"id\":\"l1\",\"text\":\"x\"},{\"id\":\"l2\",\"text\":\"y\"}],\"right\":[{\"id\":\"r1\",\"text\":\"p\"},{\"id\":\"r2\",\"text\":\"q\"}]}",
                "{\"pairs\":{\"l1\":\"r2\",\"l2\":\"r1\"}}");
        graded(connective, "{\"pairs\":{\"l1\":\"r2\",\"l2\":\"r1\"}}", "1");
        graded(connective, "{\"pairs\":{\"l1\":\"r1\",\"l2\":\"r1\"}}", "0"); // cũ: đúng hết mới có điểm
        graded(connective, "{\"pairs\":{\"l1\":\"r2\"}}", "0");
        graded(connective, "{\"pairs\":{\"l1\":\"R2\",\"l2\":\"r1\"}}", "0");

        long partial = question(null, "MATCH_OPTIONS", "{\"items\":[{\"id\":\"a\",\"text\":\"x\"},{\"id\":\"b\",\"text\":\"y\"}],\"options\":[{\"id\":\"A\",\"text\":\"1\"},{\"id\":\"B\",\"text\":\"2\"}]}",
                "{\"matches\":{\"a\":\"A\",\"b\":\"B\"}}");
        graded(partial, "{\"matches\":{\"a\":\"A\",\"b\":\"B\"}}", "1");
        graded(partial, "{\"matches\":{\"a\":\"A\",\"b\":\"A\"}}", "0.5");
        graded(partial, "{\"matches\":{\"a\":\"A\"}}", "0.5"); // mục chưa trả lời là sai
        graded(partial, "{\"matches\":{\"a\":\"A\",\"b\":\"B\",\"c\":\"A\"}}", "0.67"); // thừa mục bị trừ: 2 ÷ 3
        long all = question(null, "MATCH_OPTIONS", "{\"items\":[{\"id\":\"a\",\"text\":\"x\"},{\"id\":\"b\",\"text\":\"y\"}],\"options\":[{\"id\":\"A\",\"text\":\"1\"},{\"id\":\"B\",\"text\":\"2\"}],\"scoring\":\"ALL\"}",
                "{\"matches\":{\"a\":\"A\",\"b\":\"B\"}}");
        graded(all, "{\"matches\":{\"a\":\"A\",\"b\":\"A\"}}", "0");

        // Cách B: grader cũ so option sau khi bỏ khoảng trắng và hạ chữ thường; sau V71 key đã thành id thật nên câu trả lời cũ vẫn ra cùng kết quả
        for (String type : List.of("IELTS_MATCH_INFO", "IELTS_MATCH_HEADINGS", "IELTS_MATCH_FEATURES", "IELTS_MATCH_ENDINGS", "IELTS_MATCHING")) {
            String item = type.equals("IELTS_MATCH_HEADINGS") ? "paragraph" : type.equals("IELTS_MATCH_ENDINGS") ? "stem" : "statement";
            long q = question(options, type, "{\"" + item + "\":\"t\"}", "{\"option\":\" iv\"}");
            graded(q, "{\"option\":\"IV\"}", "1");
            graded(q, "{\"option\":\" iv \"}", "1");
            graded(q, "{\"option\":\"i\"}", "0");
            graded(q, "{\"option\":4}", "0");
        }
        long label = question(map, "IELTS_MAP", "{\"label\":\"x\"}", "{\"option\":\"q\"}");
        graded(label, "{\"option\":\"Q\"}", "1");
        graded(label, "{\"option\":\"P\"}", "0");

        long bankB = question(bankGroup, "GAP_FILL", "{\"slot\":\"b1\",\"mode\":\"BANK\"}", "{\"option\":\"W2\"}");
        graded(bankB, "{\"value\":\" w2 \"}", "1");
        graded(bankB, "{\"value\":\"w1\"}", "0");
        long select = question(null, "GAP_FILL", "{\"text\":\"{1} {2}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]},"
                + "{\"id\":\"2\",\"mode\":\"SELECT\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}]}", "{\"gaps\":{\"1\":{\"option\":\"a\"},\"2\":{\"option\":\"B\"}}}");
        graded(select, "{\"gaps\":{\"1\":\"A\",\"2\":\" b\"}}", "1");
        graded(select, "{\"gaps\":{\"1\":\"B\",\"2\":\"b\"}}", "0.5");

        migrate("71");

        var rows = jdbc.queryForList("""
                select q.type, q.variant, q.payload::text as payload, q.answer_key::text as answer_key, a.answer::text as answer, a.is_correct, a.credit
                from student_answers a join questions q on q.id = a.question_id order by a.id
                """);
        assertEquals(35, rows.size());
        for (var r : rows) {
            var input = new GradingInput(json(r.get("answer_key")), Set.of(), json(r.get("payload")), (String) r.get("variant"));
            BigDecimal credit = registry.credit(QuestionType.valueOf((String) r.get("type")), input, json(r.get("answer")));
            String where = r.get("type") + "/" + r.get("variant") + " " + r.get("payload") + " / " + r.get("answer");
            assertEquals(0, ((BigDecimal) r.get("credit")).setScale(2, java.math.RoundingMode.HALF_UP).compareTo(credit.setScale(2, java.math.RoundingMode.HALF_UP)),
                    where + " credit " + credit);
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
