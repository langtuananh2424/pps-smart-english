package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** V109: DB chặn cột suy ra lệch bảng cha; dữ liệu khớp nâng cấp được, dữ liệu lệch thì migration dừng. */
class V109ParentConsistencyMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private long course1;
    private long course2;
    private long topic1;
    private long topic2;
    private long section1;
    private long section2;

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject("insert into " + sql + " returning id", Long.class, args);
    }

    private long topic(long course) {
        long level = insert("course_levels (course_id, code, title) values (?, 'A', 'A')", course);
        return insert("topics (level_id, title) values (?, 'T')", level);
    }

    private long lesson(long topic, long section) {
        return insert("lessons (topic_id, section_id, type, title) values (?, ?, 'VOCABULARY', 'L')", topic, section);
    }

    private long bank(long topic, Long section) {
        return insert("question_banks (topic_id, section_id, title) values (?, ?, 'B')", topic, section);
    }

    private void rejected(String sql, Object... args) {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, args), sql);
    }

    @BeforeEach
    void seedOnOldSchema() {
        migrate("108");
        course1 = insert("courses (slug, title) values ('c1', 'C1')");
        course2 = insert("courses (slug, title) values ('c2', 'C2')");
        topic1 = topic(course1);
        topic2 = topic(course2);
        section1 = insert("topic_sections (topic_id, title) values (?, 'S1')", topic1);
        section2 = insert("topic_sections (topic_id, title) values (?, 'S2')", topic2);
    }

    @Test
    void rejectsMismatchedParentsAndKeepsDeleteBehaviour() {
        long lesson = lesson(topic1, section1);
        long bank = bank(topic1, section1);
        long otherBank = bank(topic2, null);
        long group = insert("question_groups (bank_id) values (?)", bank);
        long question = insert("questions (bank_id, group_id, type, prompt) values (?, ?, 'WRITING', 'Q')", bank, group);
        long cards = insert("flashcard_sets (topic_id, title) values (?, 'F')", topic1);
        long user = insert("users (email) values ('a@example.com')");
        long room = insert("classes (course_id, name, starts_on, ends_on, mode, capacity)"
                + " values (?, 'Lớp', current_date, current_date, 'ONLINE', 5)", course1);
        String member = "insert into class_members (class_id, course_id, user_id, joined_at) values (?, ?, ?, now())";
        jdbc.update(member, room, course1, user);

        migrate("109");

        rejected(member, room, course2, user);
        rejected("update lessons set section_id = ? where id = ?", section2, lesson);
        rejected("update question_banks set section_id = ? where id = ?", section2, bank);
        rejected("update flashcard_sets set section_id = ? where id = ?", section2, cards);
        rejected("update questions set bank_id = ? where id = ?", otherBank, question);
        rejected("delete from question_groups where id = ?", group);
        jdbc.update(member, room, course1, user);
        jdbc.update("update questions set group_id = null where id = ?", question);

        // xóa phần: bài và bộ còn nguyên topic, chỉ mất xếp phần
        jdbc.update("delete from topic_sections where id = ?", section1);
        for (String table : new String[] {"lessons", "question_banks"}) {
            assertEquals(1, jdbc.queryForObject("select count(*) from " + table + " where topic_id = ? and section_id is null",
                    Integer.class, topic1), table);
        }
    }

    @Test
    void stopsOnMismatchedOldDataWithoutChangingIt() {
        long lesson = lesson(topic1, section2);

        assertThrows(FlywayException.class, () -> migrate("109"));

        assertEquals(section2, jdbc.queryForObject("select section_id from lessons where id = ?", Long.class, lesson));
        assertEquals(0, jdbc.queryForObject("select count(*) from pg_constraint where conname = 'uq_classes_id_course'", Integer.class));
    }
}
