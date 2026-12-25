package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Tester D-262 (V102): nâng từ V101 có dữ liệu; lượt cũ còn nguyên, câu ghi của bản ứng dụng cũ vẫn chạy, quyền đúng role. */
class V102PlacementContactMigrationTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    /** Đúng các cột bản V101 ghi; userId null = khách. */
    private long attempt(long bank, Long userId, String hash) {
        return jdbc.queryForObject("insert into placement_attempts (bank_id, user_id, guest_token_hash, started_at, time_limit_sec, deadline_at,"
                + " answers, submitted_at, skill_results, overall_band) values (?, ?, ?, now(), 60, now(), '[{\"questionId\":1}]', now(), '{}', 4.5)"
                + " returning id", Long.class, bank, userId, hash);
    }

    @Test
    void keepsOldAttemptsAcceptsOldWritesAndGrantsOnlyAdminAndTeacher() {
        migrate("101");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        long user = jdbc.queryForObject("insert into users (email) values ('v102@example.com') returning id", Long.class);
        attempt(bank, null, "h1");
        attempt(bank, user, null);
        String columns = "select string_agg(concat_ws('|', id, bank_id, user_id, guest_token_hash, started_at, deadline_at, answers, submitted_at,"
                + " skill_results, overall_band), ';' order by id) from placement_attempts";
        String before = jdbc.queryForObject(columns, String.class);

        migrate("102");

        assertEquals(before, jdbc.queryForObject(columns, String.class));
        assertEquals(2, jdbc.queryForObject("select count(*) from placement_attempts where full_name is null and phone is null", Integer.class));
        attempt(bank, null, "h2"); // rolling deploy: bản cũ còn chạy
        assertEquals(List.of("ADMIN", "TEACHER"), jdbc.queryForList("select r.code from roles r join role_permissions rp on rp.role_id = r.id"
                + " join permissions p on p.id = rp.permission_id where p.code = 'placement.grade' order by 1", String.class));
    }
}
