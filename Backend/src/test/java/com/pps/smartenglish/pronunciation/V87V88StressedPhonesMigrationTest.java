package com.pps.smartenglish.pronunciation;

import static org.assertj.core.api.Assertions.assertThat;

import com.pps.smartenglish.support.TestPostgres;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * D-241: V87 thêm cột stressed_phones, V88 điền bản có dấu nhấn CMUdict cho mục glossary và câu Đọc to từ có sẵn. Chỉ điền khi
 * bỏ dấu nhấn ra đúng phones đang lưu; phones (phần chấm) và answer_version không đổi; code cũ vẫn ghi được.
 */
class V87V88StressedPhonesMigrationTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load()
                .migrate();
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long lesson() {
        long c = id("insert into courses (slug, title, status) values (?, 'Khóa', 'PUBLISHED') returning id", "s-" + UUID.randomUUID());
        long lv = id("insert into course_levels (course_id, code, title, status) values (?, 'A', 'A', 'PUBLISHED') returning id", c);
        long t = id("insert into topics (level_id, title, status) values (?, 'T', 'PUBLISHED') returning id", lv);
        return id("insert into lessons (topic_id, type, title, status) values (?, 'VOCABULARY', 'Bài', 'PUBLISHED') returning id", t);
    }

    private long glossary(long lesson, String phrase, String phones) {
        return id("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source, phones) values (?, ?, ?, 'nghĩa', 'MANUAL', ?)"
                + " returning id", lesson, phrase, phrase.toLowerCase() + UUID.randomUUID(), phones);
    }

    private long question(long bank, String payload) {
        return id("insert into questions (bank_id, type, prompt, payload, sort_order) values (?, 'PRONOUNCE_WORD', 'Đọc', ?::json, 1) returning id",
                bank, payload);
    }

    private String stressed(long glossaryId) {
        return jdbc.queryForObject("select stressed_phones from lesson_glossary where id = ?", String.class, glossaryId);
    }

    private String payloadField(long questionId, String key) {
        return jdbc.queryForObject("select payload->>? from questions where id = ?", String.class, key, questionId);
    }

    @Test
    void backfillsDictionaryStressOnlyWhereItMatchesTheStoredPhones() {
        migrate("86");
        long ls = lesson();
        long hello = glossary(ls, "Hello", "HH AH L OW");
        long phrase = glossary(ls, "good morning", "G UH D M AO R N IH NG");
        long edited = glossary(ls, "hello", "HH EH L OW"); // Biên tập viên sửa tay: không biết dấu nhấn
        long unknown = glossary(ls, "zzyzxq", "Z IH Z IH K S");
        long none = glossary(ls, "zzyzxq two", null);
        jdbc.update("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source, phones) "
                + "select ?, 'teacher', 't' || g, 'nghĩa', 'MANUAL', 'T IY CH ER' from generate_series(1, 2105) g", ls);
        long bank = id("insert into question_banks (title, status, is_trial, purpose) values ('Bộ', 'DRAFT', false, 'PRACTICE_SET') returning id");
        long qComputer = question(bank, "{\"word\":\"computer\",\"phones\":\"K AH M P Y UW T ER\"}");
        long qEdited = question(bank, "{\"word\":\"cat\",\"phones\":\"K AA T\"}");
        long version = id("select answer_version from questions where id = ?", qComputer);

        migrate("87");
        // ghi kiểu code cũ ngay sau V87 (rolling deploy): không biết cột mới vẫn được
        long writtenByOldCode = glossary(ls, "about", "AH B AW T");
        migrate("88");

        assertThat(stressed(hello)).isEqualTo("HH AH0 L OW1");
        assertThat(stressed(phrase)).isEqualTo("G UH1 D | M AO1 R N IH0 NG");
        assertThat(stressed(edited)).isNull();
        assertThat(stressed(unknown)).isNull();
        assertThat(stressed(none)).isNull();
        assertThat(stressed(writtenByOldCode)).isEqualTo("AH0 B AW1 T");
        assertThat(jdbc.queryForObject("select count(*) from lesson_glossary where phrase = 'teacher' and stressed_phones = 'T IY1 CH ER0'",
                Integer.class)).isEqualTo(2105);
        assertThat(jdbc.queryForObject("select phones from lesson_glossary where id = ?", String.class, hello)).isEqualTo("HH AH L OW");

        assertThat(payloadField(qComputer, "stressedPhones")).isEqualTo("K AH0 M P Y UW1 T ER0");
        assertThat(payloadField(qComputer, "phones")).isEqualTo("K AH M P Y UW T ER");
        assertThat(payloadField(qComputer, "word")).isEqualTo("computer");
        assertThat(payloadField(qEdited, "stressedPhones")).isNull();
        assertThat(payloadField(qEdited, "phones")).isEqualTo("K AA T");
        assertThat(id("select answer_version from questions where id = ?", qComputer)).isEqualTo(version);
    }
}
