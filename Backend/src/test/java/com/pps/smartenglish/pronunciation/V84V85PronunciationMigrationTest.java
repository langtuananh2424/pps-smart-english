package com.pps.smartenglish.pronunciation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pps.smartenglish.support.TestPostgres;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * FR-AI-05 (PR 199): V84 nới CHECK nguồn XP trên dữ liệu có sẵn và thêm bảng lượt/tiến độ; V85 điền lesson_glossary.phones
 * từ CMUdict theo lô cho các mục cũ. Kiểm cả tương thích ngược: code cũ (chưa biết cột phones) vẫn ghi được.
 */
class V84V85PronunciationMigrationTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load()
                .migrate();
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long user() {
        String name = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return id("insert into users (email, username, password_hash) values (?, ?, 'x') returning id", name + "@example.com", name);
    }

    private long lesson() {
        long c = id("insert into courses (slug, title, status) values (?, 'Khóa', 'PUBLISHED') returning id", "m-" + UUID.randomUUID());
        long lv = id("insert into course_levels (course_id, code, title, status) values (?, 'A', 'A', 'PUBLISHED') returning id", c);
        long t = id("insert into topics (level_id, title, status) values (?, 'T', 'PUBLISHED') returning id", lv);
        return id("insert into lessons (topic_id, type, title, status) values (?, 'VOCABULARY', 'Bài', 'PUBLISHED') returning id", t);
    }

    /** Ghi kiểu code cũ: không có cột phones. */
    private long glossary(long lesson, String phrase, String key) {
        return id("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source) values (?, ?, ?, 'nghĩa', 'MANUAL') returning id",
                lesson, phrase, key);
    }

    private String phones(long glossaryId) {
        return jdbc.queryForObject("select phones from lesson_glossary where id = ?", String.class, glossaryId);
    }

    @Test
    void v84KeepsExistingXpAndOnlyWidensTheSourceCheck() {
        migrate("83");
        long u = user();
        jdbc.update("insert into xp_events (user_id, source, ref_id, xp) values (?, 'LESSON', 1, 10), (?, 'EXERCISE', 2, 20), "
                + "(?, 'EXERCISE_HIGH', 2, 5)", u, u, u);

        migrate("84");

        assertThat(jdbc.queryForObject("select count(*) from xp_events where user_id = ?", Integer.class, u)).isEqualTo(3);
        jdbc.update("insert into xp_events (user_id, source, ref_id, xp) values (?, 'PRONUNCIATION', 1, 1)", u);
        assertThatThrownBy(() -> jdbc.update("insert into xp_events (user_id, source, ref_id, xp) values (?, 'BOGUS', 1, 1)", u))
                .isInstanceOf(DataIntegrityViolationException.class);
        // CHECK xp > 0 và unique (user, source, ref) không bị V84 gỡ nhầm
        assertThatThrownBy(() -> jdbc.update("insert into xp_events (user_id, source, ref_id, xp) values (?, 'PRONUNCIATION', 2, 0)", u))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("insert into xp_events (user_id, source, ref_id, xp) values (?, 'PRONUNCIATION', 1, 1)", u))
                .isInstanceOf(DataIntegrityViolationException.class);
        // chỉ còn đúng một CHECK theo source
        assertThat(jdbc.queryForObject("select count(*) from pg_constraint where conrelid = 'xp_events'::regclass and contype = 'c' "
                + "and pg_get_constraintdef(oid) like '%LESSON%'", Integer.class)).isEqualTo(1);
    }

    @Test
    void v84TablesRejectOutOfRangeScoresAndCascadeWithTheGlossaryEntry() {
        migrate("84");
        long u = user();
        long g = glossary(lesson(), "hello", "hello");
        assertThatThrownBy(() -> jdbc.update("insert into word_pronunciation_attempts (user_id, glossary_id, score) values (?, ?, 101)", u, g))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("insert into word_pronunciation_attempts (user_id, glossary_id, score) values (?, ?, -1)", u, g))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("insert into word_pronunciation_attempts (user_id, glossary_id, score) values (?, ?, 50)", u, g);
        jdbc.update("insert into word_pronunciation_progress (user_id, glossary_id, best_score, attempts) values (?, ?, 50, 1)", u, g);
        assertThatThrownBy(() -> jdbc.update("insert into word_pronunciation_progress (user_id, glossary_id, best_score, attempts) "
                + "values (?, ?, 50, 1)", u, g)).isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("delete from lesson_glossary where id = ?", g);
        assertThat(jdbc.queryForObject("select count(*) from word_pronunciation_attempts where glossary_id = ?", Integer.class, g)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from word_pronunciation_progress where glossary_id = ?", Integer.class, g)).isZero();
    }

    @Test
    void v85BackfillsInBatchesAndLeavesUnknownPhrasesNull() {
        migrate("83");
        long ls = lesson();
        long hello = glossary(ls, "Hello", "hello");
        long curly = glossary(ls, "Don’t", "don’t");
        long phrase = glossary(ls, "in order to", "in order to");
        long hyphen = glossary(ls, "well-known", "well-known");
        long missing = glossary(ls, "hello zzyzxq", "hello zzyzxq");
        long punctuation = glossary(ls, "!?", "!?");
        // 16 × "hello" = 64 âm > 60: không lưu chuỗi mô hình không căn nổi
        long tooLong = glossary(ls, "hello ".repeat(16).strip(), "too long");
        // hơn một lô (2000): các mục sau mục không tra được vẫn được điền
        jdbc.update("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source) "
                + "select ?, 'world', 'w' || g, 'nghĩa', 'MANUAL' from generate_series(1, 2105) g", ls);
        long last = glossary(ls, "to", "to-last");

        migrate("84");
        // ghi kiểu code cũ ngay sau V84 (rolling deploy): vẫn được, và V85 điền cho dòng này
        long writtenByOldCode = glossary(ls, "known", "known");
        migrate("85");

        assertThat(phones(hello)).isEqualTo("HH AH L OW");
        assertThat(phones(curly)).isEqualTo("D OW N T");
        assertThat(phones(phrase)).isEqualTo("IH N AO R D ER T UW");
        assertThat(phones(hyphen)).isEqualTo("W EH L N OW N");
        assertThat(phones(missing)).isNull();
        assertThat(phones(punctuation)).isNull();
        assertThat(phones(tooLong)).isNull();
        assertThat(phones(last)).isEqualTo("T UW");
        assertThat(phones(writtenByOldCode)).isEqualTo("N OW N");
        assertThat(jdbc.queryForObject("select count(*) from lesson_glossary where phrase = 'world' and phones = 'W ER L D'", Integer.class))
                .isEqualTo(2105);
        // mọi chuỗi đã điền đều chỉ gồm âm ARPAbet viết hoa, không số dấu nhấn
        assertThat(jdbc.queryForObject("select count(*) from lesson_glossary where phones is not null and phones !~ '^[A-Z]+( [A-Z]+)*$'",
                Integer.class)).isZero();

        // code cũ vẫn ghi được sau V85; dòng không có phones để null (web ẩn micro)
        long afterDeploy = glossary(ls, "hello", "hello-after");
        assertThat(phones(afterDeploy)).isNull();
    }
}
