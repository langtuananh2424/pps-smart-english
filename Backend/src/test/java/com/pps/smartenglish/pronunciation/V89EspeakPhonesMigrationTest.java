package com.pps.smartenglish.pronunciation;

import static org.assertj.core.api.Assertions.assertThat;

import com.pps.smartenglish.support.TestPostgres;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * D-242: V89 đổi chuỗi âm chấm điểm đã lưu từ ARPAbet sang token IPA espeak. Chuỗi bằng bản CMUdict thì lấy bản espeak của cụm,
 * chuỗi sửa tay hoặc cụm ngoài từ điển thì đổi từng âm; chuỗi đã là IPA giữ nguyên; câu Đọc to từ tăng answer_version.
 */
class V89EspeakPhonesMigrationTest {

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

    private String phones(long glossaryId) {
        return jdbc.queryForObject("select phones from lesson_glossary where id = ?", String.class, glossaryId);
    }

    private long version(long questionId) {
        return id("select answer_version from questions where id = ?", questionId);
    }

    private String payloadField(long questionId, String key) {
        return jdbc.queryForObject("select payload->>? from questions where id = ?", String.class, key, questionId);
    }

    @Test
    void convertsStoredArpabetToEspeakTokens() {
        migrate("88");
        long ls = lesson();
        long hello = glossary(ls, "Hello", "HH AH L OW");
        long phrase = glossary(ls, "good morning", "G UH D M AO R N IH NG");
        long edited = glossary(ls, "hello", "HH EH L OW"); // Biên tập viên sửa tay: giữ ý sửa, đổi từng âm
        long stressedEdit = glossary(ls, "zzyzxq", "Z AH Z ER");
        jdbc.update("update lesson_glossary set stressed_phones = 'Z AH1 Z ER1' where id = ?", stressedEdit);
        long unknown = glossary(ls, "zzyzxq two", "Z IH Z IH K S AH ER");
        long already = glossary(ls, "zzyzxq three", "h ə l oʊ");
        long none = glossary(ls, "zzyzxq four", null);
        jdbc.update("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source, phones) "
                + "select ?, 'teacher', 't' || g, 'nghĩa', 'MANUAL', 'T IY CH ER' from generate_series(1, 2105) g", ls);
        long bank = id("insert into question_banks (title, status, is_trial, purpose) values ('Bộ', 'DRAFT', false, 'PRACTICE_SET') returning id");
        long qComputer = question(bank, "{\"word\":\"computer\",\"phones\":\"K AH M P Y UW T ER\",\"stressedPhones\":\"K AH0 M P Y UW1 T ER0\"}");
        long qEdited = question(bank, "{\"word\":\"cat\",\"phones\":\"K AA T\"}");
        long qIpa = question(bank, "{\"word\":\"cat\",\"phones\":\"k æ t\"}");
        long v = version(qComputer);

        migrate("89");

        assertThat(phones(hello)).isEqualTo("h ə l oʊ");
        assertThat(phones(phrase)).isEqualTo("ɡ ʊ d m ɔːɹ n ɪ ŋ");
        assertThat(phones(edited)).isEqualTo("h ɛ l oʊ");
        assertThat(phones(stressedEdit)).isEqualTo("z ʌ z ɜː");
        assertThat(phones(unknown)).isEqualTo("z ɪ z ɪ k s ə ɚ");
        assertThat(phones(already)).isEqualTo("h ə l oʊ");
        assertThat(phones(none)).isNull();
        assertThat(jdbc.queryForObject("select count(*) from lesson_glossary where phrase = 'teacher' and phones = 't iː tʃ ɚ'",
                Integer.class)).isEqualTo(2105);
        assertThat(jdbc.queryForObject("select stressed_phones from lesson_glossary where id = ?", String.class, stressedEdit))
                .isEqualTo("Z AH1 Z ER1"); // hiển thị không đổi

        assertThat(payloadField(qComputer, "phones")).isEqualTo("k ə m p j uː ɾ ɚ");
        assertThat(payloadField(qComputer, "stressedPhones")).isEqualTo("K AH0 M P Y UW1 T ER0");
        assertThat(payloadField(qComputer, "word")).isEqualTo("computer");
        assertThat(version(qComputer)).isEqualTo(v + 1);
        assertThat(payloadField(qEdited, "phones")).isEqualTo("k ɑː t");
        assertThat(version(qEdited)).isEqualTo(v + 1);
        assertThat(payloadField(qIpa, "phones")).isEqualTo("k æ t");
        assertThat(version(qIpa)).isEqualTo(v);
    }
}
