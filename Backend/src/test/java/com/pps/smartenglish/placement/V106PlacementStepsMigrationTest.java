package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** D-263 (V106): nâng từ V105 có lượt ở mọi trạng thái cũ; câu ghi của bản cũ còn chạy lúc nâng cấp vẫn được. */
class V106PlacementStepsMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);
    private long bank;
    private long link;

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    /** columns: phần "cột = giá trị" đặt thêm trên lượt qua link. */
    private long attempt(String columns) {
        long id = jdbc.queryForObject("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at,"
                + " link_id) values (?, 'h', now() - interval '1 day', 60, now() - interval '1 day', ?) returning id", Long.class, bank, link);
        if (!columns.isEmpty()) {
            jdbc.update("update placement_attempts set " + columns + " where id = ?", id);
        }
        return id;
    }

    private void grades(long attempt, String speakingBand) {
        jdbc.update("insert into placement_manual_grades (attempt_id, skill) values (?, 'WRITING')", attempt);
        jdbc.update("insert into placement_manual_grades (attempt_id, skill, band, graded_at) values (?, 'SPEAKING', " + speakingBand
                + ", " + (speakingBand.equals("null") ? "null" : "now()") + ")", attempt);
    }

    private String steps(long attempt) {
        return jdbc.queryForObject("select coalesce(string_agg(concat_ws(':', skill, position, coalesce(time_limit_sec::text, '-'),"
                + " case when finished_at is not null then 'done' when started_at is not null then 'started' else 'new' end), ','"
                + " order by position), '') from placement_steps where attempt_id = ?", String.class, attempt);
    }

    private boolean flag(long attempt, String condition) {
        return jdbc.queryForObject("select " + condition + " from placement_attempts where id = ?", Boolean.class, attempt);
    }

    @Test
    void convertsOldLinkAttemptsInEveryState() {
        migrate("105");
        bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        long admin = jdbc.queryForObject("insert into users default values returning id", Long.class);
        link = jdbc.queryForObject("insert into placement_links (token_hash, bank_id, max_uses, expires_at, created_by)"
                + " values ('t', ?, 0, now() + interval '1 day', ?) returning id", Long.class, bank, admin);
        String auto = "submitted_at = now() - interval '23 hours', skill_results = '{}', writing_time_limit_sec = 3600, has_speaking = true";
        String writingDone = auto + ", writing_started_at = now() - interval '22 hours', writing_deadline_at = now() - interval '21 hours',"
                + " writing_submitted_at = now() - interval '21 hours', writing_answers = '[{\"questionId\":1,\"text\":\"a\"}]'";
        long inAuto = attempt("writing_time_limit_sec = 3600, has_speaking = true");
        long ready = attempt(auto);
        long writing = attempt(auto + ", writing_started_at = now(), writing_deadline_at = now() + interval '1 hour',"
                + " writing_draft = '[{\"questionId\":1,\"text\":\"n\"}]'");
        long waiting = attempt(writingDone);
        grades(waiting, "null");
        long done = attempt(writingDone + ", overall_band = 6");
        grades(done, "6");
        long noSpeaking = attempt(writingDone);
        jdbc.update("update placement_attempts set has_speaking = false where id = ?", noSpeaking);
        jdbc.update("insert into placement_manual_grades (attempt_id, skill) values (?, 'WRITING')", noSpeaking);
        long noWriting = attempt("submitted_at = now(), skill_results = '{}', overall_band = 5");

        migrate("106");

        attempt(""); // bản cũ còn chạy lúc nâng cấp
        assertEquals(false, flag(inAuto, "stepped"));
        assertEquals("", steps(inAuto));
        assertEquals("WRITING:1:3600:new,SPEAKING:2:-:new", steps(ready));
        assertEquals("WRITING:1:3600:started,SPEAKING:2:-:new", steps(writing));
        assertEquals("WRITING:1:3600:done,SPEAKING:2:-:started", steps(waiting));
        assertEquals("WRITING:1:3600:done,SPEAKING:2:-:done", steps(done));
        assertEquals("WRITING:1:3600:done", steps(noSpeaking));
        for (long id : new long[] {ready, writing, waiting}) {
            assertEquals(true, flag(id, "stepped and submitted_at is null"));
        }
        for (long id : new long[] {done, noSpeaking}) {
            assertEquals(true, flag(id, "stepped and submitted_at is not null"));
        }
        assertEquals(true, flag(noWriting, "not stepped and submitted_at is not null"));
        assertEquals("n", jdbc.queryForObject("select draft->0->>'text' from placement_steps where attempt_id = ? and skill = 'WRITING'",
                String.class, writing));
        assertEquals("a", jdbc.queryForObject("select answers->0->>'text' from placement_steps where attempt_id = ? and skill = 'WRITING'",
                String.class, waiting));
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_manual_grades where attempt_id = ?", Integer.class, waiting));
        assertEquals(0, jdbc.queryForObject("select count(*) from placement_manual_grades where attempt_id in (?, ?)",
                Integer.class, ready, writing));
        assertEquals(1, jdbc.queryForObject("select count(*) from placement_links where token is null and room_url is null"
                + " and skill_order is null", Integer.class));
    }
}
