package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Tester, D-267 (V108): kiểu và CHECK khớp bảng chung; câu lệnh của bản cũ vẫn chạy trên schema mới. */
class V108PlacementBankBandMigrationTesterTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private List<Map<String, Object>> columns(String table) {
        return jdbc.queryForList("select column_name, data_type, character_maximum_length, numeric_precision, numeric_scale, is_nullable"
                + " from information_schema.columns where table_name = ? and column_name in ('skill', 'min_percent', 'band') order by column_name", table);
    }

    private List<String> checks(String table) {
        return jdbc.queryForList("select pg_get_constraintdef(oid) from pg_constraint where conrelid = cast(? as regclass) and contype = 'c' order by 1",
                String.class, table);
    }

    @Test
    void matchesTheSharedTableAndKeepsOldStatementsWorking() {
        migrate("107");
        jdbc.update("insert into placement_band_rules (skill, min_percent, band) values ('READING', 0, 3.0)");
        long bank = jdbc.queryForObject("insert into question_banks (title, status, mode, purpose, time_limit_sec)"
                + " values ('Cũ', 'PUBLISHED', 'EXAM', 'PLACEMENT', 60) returning id", Long.class);
        migrate("108");

        assertEquals(3, columns("placement_bank_band_rules").size());
        assertEquals(columns("placement_band_rules"), columns("placement_bank_band_rules"));
        assertEquals(checks("placement_band_rules"), checks("placement_bank_band_rules"));

        String insert = "insert into placement_bank_band_rules (bank_id, skill, min_percent, band) values (?, 'READING', 0, 5.0)";
        jdbc.update(insert, bank);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert, bank));
        // bản cũ thay toàn bộ bảng chung và xóa đề mà không biết bảng mới
        assertEquals(1, jdbc.update("delete from placement_band_rules"));
        assertEquals(1, jdbc.queryForObject("select count(*) from placement_bank_band_rules", Integer.class));
        assertEquals(1, jdbc.update("delete from question_banks where id = ?", bank));
        assertEquals(0, jdbc.queryForObject("select count(*) from placement_bank_band_rules", Integer.class));
    }
}
