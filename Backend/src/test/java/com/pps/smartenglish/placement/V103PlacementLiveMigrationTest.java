package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** D-262 (V103): nâng từ V102 có dữ liệu; lượt cũ còn nguyên, câu ghi của bản ứng dụng cũ vẫn chạy. */
class V103PlacementLiveMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long attempt(long bank) {
        return jdbc.queryForObject("insert into placement_attempts (bank_id, guest_token_hash, started_at, time_limit_sec, deadline_at,"
                + " full_name, phone) values (?, 'h', now(), 60, now(), 'Cũ', '0912345678') returning id", Long.class, bank);
    }

    @Test
    void keepsOldRowsAcceptsOldWritesAndWritingSkill() {
        migrate("102");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        attempt(bank);
        String columns = "select concat_ws('|', id, bank_id, full_name, phone, started_at) from placement_attempts";
        String before = jdbc.queryForObject(columns, String.class);

        migrate("103");

        assertEquals(before, jdbc.queryForObject(columns, String.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from placement_attempts where link_id is null and exam_code is null"
                + " and writing_time_limit_sec is null", Integer.class));
        attempt(bank); // rolling deploy: bản cũ còn chạy
        jdbc.update("insert into questions (bank_id, type, prompt, payload, skill) values (?, 'WRITING', 'p', '{}', 'WRITING')", bank);
    }
}
