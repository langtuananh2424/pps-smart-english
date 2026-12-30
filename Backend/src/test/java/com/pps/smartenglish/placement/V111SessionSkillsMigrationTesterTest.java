package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Tester, D-269 (V111): ca và lượt cũ coi là đủ kỹ năng, câu ghi của bản cũ (không biết cột mới) vẫn chạy. */
class V111SessionSkillsMigrationTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    @Test
    void oldRowsAndOldWritesCountAsComplete() {
        migrate("110");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        long user = jdbc.queryForObject("insert into users default values returning id", Long.class);
        String link = "insert into placement_links (token_hash, bank_id, max_uses, expires_at, created_by) values (?, ?, 1, now(), " + user + ")";
        String attempt = "insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at)"
                + " values (?, ?, now(), 60, now())";
        jdbc.update(link, "a", bank);
        jdbc.update(attempt, bank, "a");
        migrate("111");
        jdbc.update(link, "b", bank);
        jdbc.update(attempt, bank, "b");

        assertEquals(2, jdbc.queryForObject("select count(*) from placement_links where skills is null", Integer.class));
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_attempts where not partial", Integer.class));
    }
}
