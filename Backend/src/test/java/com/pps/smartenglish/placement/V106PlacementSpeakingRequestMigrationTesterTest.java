package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Tester, D-263 (V106): nâng từ V105 có dữ liệu; lượt cũ giữ nguyên ca, câu ghi của bản cũ còn chạy song song vẫn được. */
class V106PlacementSpeakingRequestMigrationTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private void booked(long bank, long session) {
        jdbc.update("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at, submitted_at,"
                + " writing_time_limit_sec, has_speaking, session_id) values (?, 'h', now(), 60, now(), now(), 3600, true, ?)", bank, session);
    }

    @Test
    void bookedRowsKeepTheirSeatAndHaveNoRequest() {
        migrate("105");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        long admin = jdbc.queryForObject("insert into users default values returning id", Long.class);
        long session = jdbc.queryForObject("insert into placement_sessions (starts_at, entry_until, capacity, created_by)"
                + " values (now(), now() + interval '1 hour', 5, ?) returning id", Long.class, admin);
        booked(bank, session);

        migrate("106");

        booked(bank, session);
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_attempts where session_id = ?"
                + " and speaking_requested_at is null and speaking_declined_at is null", Integer.class, session));
    }
}
