package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** D-202: LISTEN_RECORD và 4 kiểu VIDEO_* thành SPEAKING + biến thể; payload, phiên bản đáp án, bản ghi nói, job chấm và câu trả lời giữ nguyên. */
class V73SpeakingMigrationTest {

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
        return insert(db, "question_banks", Map.of("topic_id", topic, "title", "V73", "mode", "PRACTICE"));
    }

    private static long question(JdbcTemplate db, long bank, String type, Long group, String payload) {
        return db.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, payload, answer_version)
                values (?, ?, ?, ?, cast(? as jsonb), 4) returning id
                """, Long.class, bank, group, type, type, payload);
    }

    private static JsonNode json(String value) {
        try {
            return JSON.readTree(value);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void migratesEachLegacyTypeToSpeakingVariantKeepingPayloadAndAnswers() {
        migrate(dataSource, "72");
        long bank = bank(jdbc, "v73-speaking");
        long audioGroup = insert(jdbc, "question_groups", Map.of("bank_id", bank, "sort_order", 0, "title", "Audio"));
        long videoGroup = insert(jdbc, "question_groups", Map.of("bank_id", bank, "sort_order", 1, "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 300));
        String listenPayload = "{\"prompt\":\"Repeat.\",\"maxSeconds\":30}";
        String shortPayload = "{\"at\":45,\"prompt\":\"What did you do?\"}";
        String cuePayload = "{\"at\":60,\"prompt\":\"Describe.\",\"cue\":\"Where?\"}";
        String discussPayload = "{\"at\":90,\"prompt\":\"Which?\",\"instruction\":\"Explain.\"}";
        String picturePayload = "{\"at\":120,\"prompt\":\"Describe the picture.\"}";
        long listen = question(jdbc, bank, "LISTEN_RECORD", audioGroup, listenPayload);
        long shortQ = question(jdbc, bank, "VIDEO_SHORT", videoGroup, shortPayload);
        long cue = question(jdbc, bank, "VIDEO_CUE", videoGroup, cuePayload);
        long discuss = question(jdbc, bank, "VIDEO_DISCUSS", videoGroup, discussPayload);
        long picture = question(jdbc, bank, "VIDEO_PICTURE", videoGroup, picturePayload);
        long free = question(jdbc, bank, "SPEAKING", null, "{\"part\":1,\"prompt\":\"Hi\"}");

        long user = insert(jdbc, "users", Map.of("email", "v73-speaking@example.test"));
        long attempt = insert(jdbc, "student_exercise_attempts", Map.of("bank_id", bank, "user_id", user, "max_score", 2));
        long job = jdbc.queryForObject("insert into ai_jobs (user_id, kind, status, input, attempt_id) values (?, 'SPEAKING_GRADE', 'DONE', cast(? as json), ?) returning id",
                Long.class, user, "{\"reflexType\":\"VIDEO_CUE\"}", attempt);
        long submission = jdbc.queryForObject("""
                insert into speaking_submissions (user_id, question_id, status, object_key, max_seconds, max_bytes, upload_expires_at, job_id)
                values (?, ?, 'GRADED', 'v73/key', 60, 1000, CURRENT_TIMESTAMP, ?) returning id
                """, Long.class, user, cue, job);
        jdbc.update("insert into student_answers (attempt_id, question_id, is_correct, credit, answer_version) values (?, ?, null, 0.8, 4)", attempt, cue);

        migrate(dataSource, "73");

        assertQuestion(listen, "AFTER_AUDIO", listenPayload);
        assertQuestion(shortQ, "VIDEO_SHORT", shortPayload);
        assertQuestion(cue, "VIDEO_CUE", cuePayload);
        assertQuestion(discuss, "VIDEO_DISCUSS", discussPayload);
        assertQuestion(picture, "VIDEO_PICTURE", picturePayload);
        assertEquals(null, jdbc.queryForObject("select variant from questions where id = ?", String.class, free));
        assertEquals(6, jdbc.queryForObject("select count(*) from questions where type = 'SPEAKING'", Integer.class));
        assertEquals(videoGroup, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, cue));

        // bản ghi, job và câu trả lời không đổi: reflexType vẫn là chuỗi VIDEO_CUE, trỏ đúng câu cũ
        assertEquals("VIDEO_CUE", json(jdbc.queryForObject("select input::text from ai_jobs where id = ?", String.class, job)).get("reflexType").asText());
        assertEquals(cue, jdbc.queryForObject("select question_id from speaking_submissions where id = ?", Long.class, submission));
        assertEquals(0, new java.math.BigDecimal("0.8").compareTo(jdbc.queryForObject("select credit from student_answers where question_id = ?", java.math.BigDecimal.class, cue)));

        for (String retired : List.of("LISTEN_RECORD", "VIDEO_SHORT", "VIDEO_CUE", "VIDEO_DISCUSS", "VIDEO_PICTURE")) {
            assertThrows(DataIntegrityViolationException.class, () -> question(jdbc, bank, retired, null, "{}"), retired);
        }
        for (String variant : List.of("AFTER_AUDIO", "VIDEO_SHORT", "VIDEO_CUE", "VIDEO_DISCUSS", "VIDEO_PICTURE")) {
            jdbc.update("update questions set variant = ? where id = ?", variant, free);
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update questions set variant = 'NOPE' where id = ?", free));
    }

    private void assertQuestion(long id, String variant, String payload) {
        var row = jdbc.queryForMap("select type, variant, payload::text, answer_version from questions where id = ?", id);
        assertEquals("SPEAKING", row.get("type"));
        assertEquals(variant, row.get("variant"));
        assertEquals(json(payload), json((String) row.get("payload")));
        assertEquals(4, row.get("answer_version"));
    }

    @Test
    void migratesAnEmptyDatabase() {
        migrate(dataSource, "73");
        assertEquals(0, jdbc.queryForObject("select count(*) from questions", Integer.class));
    }

    /** setup chèn dữ liệu không đổi được; V73 phải dừng và không để dấu vết nửa vời. */
    private void expectAbort(String label, String type, String payload, String variant) {
        var ds = TestPostgres.freshDatabase();
        var db = new JdbcTemplate(ds);
        migrate(ds, "72");
        long bank = bank(db, "v73-tx");
        long ok = question(db, bank, "LISTEN_RECORD", null, "{\"prompt\":\"x\"}");
        long bad = question(db, bank, type, null, payload);
        if (variant != null) {
            db.update("update questions set variant = ? where id = ?", variant, bad);
        }
        assertThrows(FlywayException.class, () -> migrate(ds, "73"), label);
        assertEquals("LISTEN_RECORD", db.queryForObject("select type from questions where id = ?", String.class, ok));
    }

    @Test
    void unconvertibleDataAbortsTheWholeMigrationAtomically() {
        expectAbort("at thiếu", "VIDEO_SHORT", "{\"prompt\":\"x\"}", null);
        expectAbort("at là chuỗi", "VIDEO_CUE", "{\"at\":\"1:30\",\"prompt\":\"x\",\"cue\":\"y\"}", null);
        expectAbort("kiểu cũ đã có variant", "VIDEO_PICTURE", "{\"at\":5,\"prompt\":\"x\"}", "TF");
        expectAbort("LISTEN_RECORD đã có variant", "LISTEN_RECORD", "{\"prompt\":\"x\"}", "TF");
    }
}
