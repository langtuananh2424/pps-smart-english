package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Tester, D-268 (V110): điểm IELTS cũ còn nguyên, câu ghi của bản cũ vẫn chạy, bảng chung không trùng mốc. */
class V110CefrManualSkillsMigrationTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    @Test
    void keepsOldGradesAndOldWritesAndGuardsTheSharedTable() {
        migrate("109");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        long attempt = jdbc.queryForObject("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at)"
                + " values (?, 'h', now(), 60, now()) returning id", Long.class, bank);
        String oldGrade = "insert into placement_manual_grades (attempt_id, skill, band, graded_at) values (?, ?, 6.5, now())";
        String oldRule = "insert into placement_level_rules (bank_id, skill, min_percent, level) values (?, 'READING', ?, 'A1')";
        jdbc.update(oldGrade, attempt, "WRITING");
        jdbc.update(oldRule, bank, 0);
        migrate("110");

        jdbc.update(oldGrade, attempt, "SPEAKING");
        jdbc.update(oldRule, bank, 50);
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_manual_grades where band = 6.5 and graded_at is not null"
                + " and percent is null and level is null", Integer.class));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(oldRule, bank, 50));

        jdbc.update(oldRule, null, 0);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(oldRule, null, 0));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update placement_manual_grades set percent = 101"));
    }
}
