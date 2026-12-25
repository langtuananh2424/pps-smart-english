package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** D-262 (V104): nâng từ V103 có dữ liệu; lượt cũ không có Nói, câu ghi của bản đợt 2 còn chạy song song vẫn được. */
class V104PlacementSpeakingMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private void attempt(long bank) {
        jdbc.update("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at)"
                + " values (?, 'h', now(), 60, now())", bank);
    }

    @Test
    void oldRowsHaveNoSpeakingAndOldWritesStillWork() {
        migrate("103");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        attempt(bank);

        migrate("104");

        attempt(bank);
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_attempts where not has_speaking and not speaking_retake"
                + " and speaking_invited_at is null and speaking_absent_at is null and speaking_room_url is null", Integer.class));
    }
}
