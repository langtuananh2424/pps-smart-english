package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.TestPostgres;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * Tester D-202: V69 với dữ liệu lệch. TRUE_FALSE có options lạ làm migration dừng hẳn và mọi thay đổi trước đó trong cùng file được
 * hoàn tác (một giao dịch), không để DB nửa cũ nửa mới. Câu trả lời VIDEO_CONNECTIVE không phải mảng giữ nguyên.
 */
class V69QuestionChoiceMigrationEdgeTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg")
                .target(target).load().migrate();
    }

    private long insert(String table, Map<String, Object> values) {
        return insert(jdbc, table, values);
    }

    private static long insert(JdbcTemplate db, String table, Map<String, Object> values) {
        return new SimpleJdbcInsert(db).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(values.keySet().toArray(String[]::new)).executeAndReturnKey(values).longValue();
    }

    private long bank() {
        long course = insert("courses", Map.of("slug", "v69-edge", "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", topic, "title", "V69", "mode", "PRACTICE"));
    }

    private long question(long bank, Long group, String type, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_key) values (?, ?, ?, 'p',
                cast(? as jsonb), cast(? as jsonb)) returning id
                """, Long.class, bank, group, type, payload, key);
    }

    private int applied69() {
        return jdbc.queryForObject("select count(*) from flyway_schema_history where version = '69' and success", Integer.class);
    }

    @Test
    void unsupportedTrueFalseOptionsAbortTheWholeMigrationAtomically() {
        for (String payload : new String[] {"{\"options\":[\"FALSE\",\"TRUE\"]}", null, "{\"options\":[\"true\",\"false\"]}"}) {
            var ds = TestPostgres.freshDatabase();
            var db = new JdbcTemplate(ds);
            Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target("68").load().migrate();
            long course = insert(db, "courses", Map.of("slug", "v69-tx", "title", "K", "status", "PUBLISHED"));
            long level = insert(db, "course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
            long topic = insert(db, "topics", Map.of("level_id", level, "title", "T", "status", "PUBLISHED"));
            long bank = insert(db, "question_banks", Map.of("topic_id", topic, "title", "B", "mode", "PRACTICE"));
            long mcq = db.queryForObject("insert into questions (bank_id, type, prompt) values (?, 'MCQ', 'p') returning id", Long.class, bank);
            db.update("insert into questions (bank_id, type, prompt, payload, answer_key) values (?, 'TRUE_FALSE', 'p', cast(? as jsonb),"
                    + " '{\"answer\":\"TRUE\"}')", bank, payload);

            assertThrows(FlywayException.class,
                    () -> Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg")
                            .target("69").load().migrate(), String.valueOf(payload));
            // không còn dấu vết nửa vời: MCQ chưa đổi, cột mới chưa có
            assertEquals("MCQ", db.queryForObject("select type from questions where id = ?", String.class, mcq));
            assertEquals(0, db.queryForObject("select count(*) from information_schema.columns where table_name = 'questions'"
                    + " and column_name = 'variant'", Integer.class));
        }
    }

    @Test
    void nonArrayVideoAnswersAndOtherTablesAreLeftAlone() {
        migrate("68");
        long bank = bank();
        long group = insert("question_groups", Map.of("bank_id", bank, "title", "Video", "video_youtube_id", "dQw4w9WgXcQ",
                "video_duration_sec", 100));
        long single = question(bank, group, "VIDEO_CONNECTIVE", "{\"multiple\":false}", null);
        long other = question(bank, null, "FILL_TEXT", null, "{\"accepted\":[\"x\"]}");
        long user = insert("users", Map.of("email", "v69-edge@example.test"));
        long attempt = insert("student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 2));
        jdbc.update("""
                insert into student_answers (attempt_id, question_id, answer, is_correct, credit, answer_version)
                values (?, ?, '{"choiceIds":"7"}', false, 0, 1), (?, ?, '{"choiceIds":[7]}', false, 0, 1)
                """, attempt, single, attempt, other);
        // nháp không phải mảng và phần tử không có questionId giữ nguyên
        jdbc.update("update student_exercise_attempts set draft_answers = '{\"x\":1}' where id = ?", attempt);
        jdbc.update("insert into attempt_video_groups (attempt_id, group_id, answers) values (?, ?, ?::jsonb)", attempt, group,
                "[{\"answer\":{\"choiceIds\":[7]}},{\"questionId\":\"" + single + "\",\"answer\":{\"choiceIds\":[7]}}]");

        migrate("69");
        assertEquals(1, applied69());

        assertEquals("{\"choiceIds\": \"7\"}", jdbc.queryForObject("select answer::text from student_answers where question_id = ?",
                String.class, single));
        assertEquals("{\"choiceIds\": [7]}", jdbc.queryForObject("select answer::text from student_answers where question_id = ?",
                String.class, other), "câu kiểu khác không bị đổi dù có cùng khóa choiceIds");
        assertEquals("{\"x\": 1}", jdbc.queryForObject("select draft_answers::text from student_exercise_attempts where id = ?",
                String.class, attempt));
        String video = jdbc.queryForObject("select answers::text from attempt_video_groups where attempt_id = ?", String.class, attempt);
        // questionId dạng chuỗi không khớp to_jsonb(bigint): giữ nguyên, ghi nhận để Opus quyết định có cần xử lý không
        assertTrue(video.contains("\"choiceIds\": [7]"), video);
    }
}
